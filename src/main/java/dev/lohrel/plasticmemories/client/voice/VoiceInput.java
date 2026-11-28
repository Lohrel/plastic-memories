package dev.lohrel.plasticmemories.client.voice;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.LongSupplier;

/**
 * Speech to text on the game's side (ADR 030): starts the speech program when it is turned on, tells it
 * when to listen, and hands what it heard to the private conversation. Called from the client tick.
 */
public final class VoiceInput {
    /** Loading takes about a second; this long means the program is stuck, not slow. */
    static final long READY_TIMEOUT_MILLIS = 30_000;

    /** The running speech program, behind an interface so these rules can be tested without one. */
    public interface Helper {
        void send(String command);

        List<String> drainEvents();

        boolean alive();

        void stop();
    }

    public interface Launcher {
        Helper start() throws Unavailable;
    }

    public interface Output {
        /** Sends what she heard to the open private conversation, exactly as if typed. */
        void deliver(String text);

        void notice(String message);

        /** She is still answering the last line; a new one now would be turned away. */
        boolean busy();
    }

    /** The program can't run here, with a reason the player can act on. */
    public static final class Unavailable extends Exception {
        public Unavailable(String reason) {
            super(reason);
        }
    }

    public enum Status {
        OFF,
        LOADING,
        READY,
        LISTENING,
        HEARING,
        WORKING,
        FAILED
    }

    private final Launcher launcher;
    private final Output output;
    private final LongSupplier clock;
    private VoiceInputMode mode;
    private Helper helper;
    private long startedAt;
    private boolean failed;
    private String problem = "";
    private boolean ready;
    private boolean microphoneOpen;
    private boolean hearing;
    private boolean working;
    private boolean pushing;
    private boolean detecting;
    /** The key was refused (no conversation, no microphone): quiet until it is let go. */
    private boolean refusedPush;
    /** The microphone would not open: voice detection waits for the next conversation. */
    private boolean microphoneRefused;
    /** Phrases heard while she was still answering, sent together once she is done. */
    private final StringBuilder held = new StringBuilder();
    private boolean toldCut;
    /** The NPC the player was talking to at the last tick; what was heard belongs to that conversation. */
    private UUID conversation;
    /** Sent FLUSH and waiting for FLUSHED: any text before it was heard for the previous conversation. */
    private boolean flushing;

    public VoiceInput(Launcher launcher, Output output, VoiceInputMode saved) {
        this(launcher, output, saved, () -> System.nanoTime() / 1_000_000);
    }

    VoiceInput(Launcher launcher, Output output, VoiceInputMode saved, LongSupplier clock) {
        this.launcher = Objects.requireNonNull(launcher, "launcher");
        this.output = Objects.requireNonNull(output, "output");
        this.mode = Objects.requireNonNull(saved, "saved");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public VoiceInputMode mode() {
        return mode;
    }

    /** Why it is not running, for the settings screen; empty when nothing went wrong. */
    public String problem() {
        return problem;
    }

    /** Turning it on starts the program (the model loads then, and only then); off stops it. */
    public void setMode(VoiceInputMode mode) {
        Objects.requireNonNull(mode, "mode");
        VoiceInputMode previous = this.mode;
        this.mode = mode;
        if (mode == VoiceInputMode.OFF) {
            stop();
            return;
        }
        if (helper != null && previous != mode) {
            if (pushing) {
                helper.send("PUSH_END");
                pushing = false;
            }
            if (detecting && mode != VoiceInputMode.VOICE_DETECTION) {
                helper.send("DETECT_OFF");
                detecting = false;
            }
        }
        // Choosing a mode again is how a player retries after a failure.
        failed = false;
        microphoneRefused = false;
        refusedPush = false;
        start();
    }

    /** Left on from an earlier session, it starts when the player joins a world, unless it failed. */
    public void joinedWorld() {
        if (mode != VoiceInputMode.OFF && !failed) {
            start();
        }
    }

    public Status status() {
        if (helper == null) {
            return failed ? Status.FAILED : Status.OFF;
        }
        if (!ready) {
            return Status.LOADING;
        }
        if (working) {
            return Status.WORKING;
        }
        if (hearing) {
            return Status.HEARING;
        }
        return microphoneOpen ? Status.LISTENING : Status.READY;
    }

    /** Whether push to talk is recording right now. */
    public boolean pushing() {
        return pushing;
    }

    /** @param talkingTo the NPC of the open private conversation, or null when there is none */
    public void tick(UUID talkingTo, boolean keyDown) {
        if (helper == null) {
            conversation = talkingTo;
            return;
        }
        if (!Objects.equals(talkingTo, conversation)) {
            leaveConversation(keyDown);
            conversation = talkingTo;
        }
        boolean inConversation = talkingTo != null;
        // Events first: a program that failed to load says why just before it exits.
        for (String line : helper.drainEvents()) {
            HelperEvent.parse(line).ifPresent(event -> handle(event, inConversation));
            if (helper == null) {
                return;
            }
        }
        if (!helper.alive()) {
            fail("Speech to text stopped unexpectedly. Choose a mode again in the voice settings to retry.");
            return;
        }
        if (!ready) {
            if (clock.getAsLong() - startedAt > READY_TIMEOUT_MILLIS) {
                fail("Speech to text took too long to load; see config/plastic_memories/voice/helper.log.");
            }
            return;
        }
        if (inConversation && !held.isEmpty() && !output.busy()) {
            output.deliver(held.toString());
            held.setLength(0);
            toldCut = false;
        }
        if (mode == VoiceInputMode.PUSH_TO_TALK) {
            push(inConversation, keyDown);
        } else if (mode == VoiceInputMode.VOICE_DETECTION) {
            boolean listen = inConversation && !microphoneRefused;
            if (detecting != listen) {
                detecting = listen;
                helper.send(detecting ? "DETECT_ON" : "DETECT_OFF");
            }
        }
    }

    public void stop() {
        if (helper != null) {
            helper.stop();
        }
        helper = null;
        failed = false;
        problem = "";
        resetState();
    }

    /**
     * The conversation ended or changed to another NPC: nothing heard for it may reach the next one. The
     * program drops what it is still recording or transcribing and confirms with FLUSHED.
     */
    private void leaveConversation(boolean keyDown) {
        held.setLength(0);
        toldCut = false;
        microphoneRefused = false;
        if (conversation == null || !ready) {
            return;
        }
        if (pushing) {
            helper.send("PUSH_END");
            pushing = false;
            refusedPush = keyDown;
        }
        helper.send("FLUSH");
        flushing = true;
    }

    private void push(boolean inConversation, boolean keyDown) {
        if (pushing && (!keyDown || !inConversation)) {
            helper.send("PUSH_END");
            pushing = false;
            // Let go of the key before anything more is said about it.
            refusedPush = keyDown;
            return;
        }
        if (!keyDown) {
            refusedPush = false;
            return;
        }
        if (pushing || refusedPush) {
            return;
        }
        if (inConversation) {
            helper.send("PUSH_START");
            pushing = true;
        } else {
            output.notice("Start a conversation first: /plasticmemories \"name\".");
            refusedPush = true;
        }
    }

    private void handle(HelperEvent event, boolean inConversation) {
        switch (event.kind()) {
            case READY -> ready = true;
            case LISTENING -> microphoneOpen = true;
            case IDLE -> {
                microphoneOpen = false;
                hearing = false;
            }
            case HEARING -> hearing = true;
            case WORKING -> {
                working = true;
                hearing = false;
            }
            case NOTHING -> working = false;
            case FLUSHED -> flushing = false;
            case TEXT -> {
                working = false;
                if (inConversation && !flushing) {
                    hold(event.text());
                }
            }
            case ERROR_MODEL -> fail("Speech to text could not load its model; see config/plastic_memories/voice/helper.log.");
            case ERROR_MICROPHONE -> {
                // Told once; the program has already stopped listening.
                if (!microphoneRefused && !refusedPush) {
                    output.notice("Speech to text stopped listening: no microphone could be used. "
                            + "Details are in config/plastic_memories/voice/helper.log.");
                }
                microphoneRefused = mode == VoiceInputMode.VOICE_DETECTION;
                refusedPush = pushing || refusedPush;
                pushing = false;
                detecting = false;
            }
            case ERROR_FAILED -> {
                working = false;
                output.notice("Speech to text could not make out that phrase.");
            }
        }
    }

    /** Joins phrases that arrive while she is answering; the first that fits a chat line goes at once otherwise. */
    private void hold(String text) {
        if (!held.isEmpty()) {
            held.append(' ');
        }
        held.append(text);
        if (held.length() > HelperEvent.MAX_TEXT) {
            held.setLength(HelperEvent.MAX_TEXT);
            if (!toldCut) {
                output.notice("Part of what you said was cut: one message holds " + HelperEvent.MAX_TEXT
                        + " characters.");
                toldCut = true;
            }
        }
        if (!output.busy()) {
            output.deliver(held.toString().strip());
            held.setLength(0);
            toldCut = false;
        }
    }

    private void start() {
        if (helper != null) {
            return;
        }
        try {
            helper = launcher.start();
            startedAt = clock.getAsLong();
            problem = "";
            resetState();
        } catch (Unavailable unavailable) {
            problem = unavailable.getMessage();
            output.notice(problem);
            failed = true;
        }
    }

    private void fail(String reason) {
        if (helper != null) {
            helper.stop();
        }
        helper = null;
        failed = true;
        problem = reason;
        output.notice(reason);
        resetState();
    }

    private void resetState() {
        ready = false;
        microphoneOpen = false;
        hearing = false;
        working = false;
        pushing = false;
        detecting = false;
        refusedPush = false;
        microphoneRefused = false;
        flushing = false;
        held.setLength(0);
        toldCut = false;
    }
}
