package dev.lohrel.plasticmemories.voicehelper;

import java.util.Optional;

/**
 * The lines the mod and this program exchange: commands come in on standard input, events go out on
 * standard output, one per line. The mod's {@code HelperEvent} reads the events; keep both in step.
 */
final class Protocol {
    /** Minecraft's chat line limit: what she hears is sent as if typed, so it must fit one. */
    static final int MAX_TEXT = 256;

    enum Command {
        PUSH_START,
        PUSH_END,
        DETECT_ON,
        DETECT_OFF,
        /** The conversation changed: drop everything heard so far, then say FLUSHED. */
        FLUSH,
        QUIT
    }

    static final String READY = "READY";
    /** The microphone is open. */
    static final String LISTENING = "LISTENING";
    /** The microphone is closed. */
    static final String IDLE = "IDLE";
    /** Voice detection hears someone speaking. */
    static final String HEARING = "HEARING";
    /** A phrase is being turned into text. */
    static final String WORKING = "WORKING";
    static final String NOTHING = "NOTHING";
    static final String FLUSHED = "FLUSHED";
    static final String ERROR_MODEL = "ERROR MODEL";
    static final String ERROR_MICROPHONE = "ERROR MICROPHONE";
    static final String ERROR_FAILED = "ERROR FAILED";

    private Protocol() {
    }

    static Optional<Command> command(String line) {
        try {
            return Optional.of(Command.valueOf(line.strip()));
        } catch (IllegalArgumentException unknown) {
            return Optional.empty();
        }
    }

    /** The event for what was heard: one line, no control characters, no longer than a chat line. */
    static String text(String heard) {
        String clean = heard.replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").strip();
        if (clean.isEmpty()) {
            return NOTHING;
        }
        return "TEXT " + (clean.length() > MAX_TEXT ? clean.substring(0, MAX_TEXT).strip() : clean);
    }
}
