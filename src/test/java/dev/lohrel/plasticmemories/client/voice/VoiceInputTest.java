package dev.lohrel.plasticmemories.client.voice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class VoiceInputTest {
    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-00000000a11c");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-000000000b0b");

    private final FakeHelper helper = new FakeHelper();
    private final List<String> delivered = new ArrayList<>();
    private final List<String> notices = new ArrayList<>();
    private int starts;
    private String unavailable;
    private long now;
    private boolean busy;

    private final VoiceInput voice = new VoiceInput(() -> {
        if (unavailable != null) {
            throw new VoiceInput.Unavailable(unavailable);
        }
        starts++;
        return helper;
    }, new VoiceInput.Output() {
        @Override
        public void deliver(String text) {
            delivered.add(text);
        }

        @Override
        public void notice(String message) {
            notices.add(message);
        }

        @Override
        public boolean busy() {
            return busy;
        }
    }, VoiceInputMode.OFF, () -> now);

    @Test
    void nothingStartsWhileSpeechToTextIsOff() {
        voice.joinedWorld();
        voice.tick(ALICE, true);

        assertEquals(0, starts);
        assertEquals(VoiceInput.Status.OFF, voice.status());
    }

    @Test
    void turningItOnStartsTheProgramOnceAndOffStopsIt() {
        voice.setMode(VoiceInputMode.PUSH_TO_TALK);
        voice.setMode(VoiceInputMode.VOICE_DETECTION);
        voice.joinedWorld();
        assertEquals(1, starts);
        assertEquals(VoiceInput.Status.LOADING, voice.status());

        voice.setMode(VoiceInputMode.OFF);

        assertTrue(helper.stopped);
        assertEquals(VoiceInput.Status.OFF, voice.status());
    }

    @Test
    void leftOnItStartsWhenThePlayerJoinsAWorld() {
        VoiceInput restored = new VoiceInput(() -> {
            starts++;
            return helper;
        }, new VoiceInput.Output() {
            @Override
            public void deliver(String text) {
            }

            @Override
            public void notice(String message) {
            }

            @Override
            public boolean busy() {
                return false;
            }
        }, VoiceInputMode.PUSH_TO_TALK, () -> 0L);
        assertEquals(0, starts);

        restored.joinedWorld();

        assertEquals(1, starts);
    }

    @Test
    void missingFilesAreToldAndNothingRuns() {
        unavailable = "missing silero_vad.onnx";

        voice.setMode(VoiceInputMode.PUSH_TO_TALK);

        assertEquals(List.of("missing silero_vad.onnx"), notices);
        assertEquals(VoiceInput.Status.FAILED, voice.status());
    }

    @Test
    void pushToTalkRecordsWhileTheKeyIsHeld() {
        ready(VoiceInputMode.PUSH_TO_TALK);

        voice.tick(ALICE, true);
        voice.tick(ALICE, true);
        voice.tick(ALICE, false);

        assertEquals(List.of("PUSH_START", "PUSH_END"), helper.sent);
    }

    @Test
    void pushToTalkOutsideAConversationRecordsNothingAndSaysWhy() {
        ready(VoiceInputMode.PUSH_TO_TALK);

        voice.tick(null, true);
        voice.tick(null, true);
        voice.tick(null, false);

        assertTrue(helper.sent.isEmpty());
        assertEquals(1, notices.size());
    }

    @Test
    void theKeyDoesNothingBeforeTheModelIsLoaded() {
        voice.setMode(VoiceInputMode.PUSH_TO_TALK);

        voice.tick(ALICE, true);

        assertTrue(helper.sent.isEmpty());
    }

    @Test
    void leavingTheConversationEndsARecording() {
        ready(VoiceInputMode.PUSH_TO_TALK);
        voice.tick(ALICE, true);

        voice.tick(null, true);

        assertEquals(List.of("PUSH_START", "PUSH_END", "FLUSH"), helper.sent);
    }

    @Test
    void voiceDetectionListensOnlyDuringAConversation() {
        ready(VoiceInputMode.VOICE_DETECTION);

        voice.tick(null, false);
        voice.tick(ALICE, false);
        voice.tick(ALICE, false);
        voice.tick(null, false);

        assertEquals(List.of("DETECT_ON", "FLUSH", "DETECT_OFF"), helper.sent);
    }

    @Test
    void switchingModesStopsWhatTheOldModeWasDoing() {
        ready(VoiceInputMode.VOICE_DETECTION);
        voice.tick(ALICE, false);

        voice.setMode(VoiceInputMode.PUSH_TO_TALK);
        voice.tick(ALICE, false);

        assertEquals(List.of("DETECT_ON", "DETECT_OFF"), helper.sent);
        assertEquals(1, starts);
    }

    @Test
    void whatSheHearsIsSentToTheConversation() {
        ready(VoiceInputMode.PUSH_TO_TALK);
        helper.events.add("WORKING");
        voice.tick(ALICE, false);
        assertEquals(VoiceInput.Status.WORKING, voice.status());

        helper.events.add("TEXT come with me");
        voice.tick(ALICE, false);

        assertEquals(List.of("come with me"), delivered);
        assertEquals(VoiceInput.Status.READY, voice.status());
    }

    @Test
    void whatIsHeardAfterTheConversationEndedGoesNowhere() {
        ready(VoiceInputMode.PUSH_TO_TALK);
        helper.events.add("TEXT come with me");

        voice.tick(null, false);

        assertTrue(delivered.isEmpty());
    }

    @Test
    void statusFollowsTheMicrophone() {
        ready(VoiceInputMode.VOICE_DETECTION);
        helper.events.add("LISTENING");
        voice.tick(ALICE, false);
        assertEquals(VoiceInput.Status.LISTENING, voice.status());

        helper.events.add("HEARING");
        voice.tick(ALICE, false);
        assertEquals(VoiceInput.Status.HEARING, voice.status());

        helper.events.add("IDLE");
        voice.tick(ALICE, false);
        assertEquals(VoiceInput.Status.READY, voice.status());
    }

    @Test
    void aModelThatWillNotLoadStopsTheProgram() {
        voice.setMode(VoiceInputMode.PUSH_TO_TALK);
        helper.events.add("ERROR MODEL");

        voice.tick(ALICE, false);

        assertTrue(helper.stopped);
        assertEquals(VoiceInput.Status.FAILED, voice.status());
        assertEquals(1, notices.size());
    }

    @Test
    void aProgramThatDiesIsToldOnceAndNotRestartedBehindThePlayersBack() {
        ready(VoiceInputMode.PUSH_TO_TALK);
        helper.alive = false;

        voice.tick(ALICE, false);
        voice.tick(ALICE, false);
        voice.joinedWorld();

        assertEquals(1, notices.size());
        assertEquals(1, starts);
        assertEquals(VoiceInput.Status.FAILED, voice.status());
    }

    @Test
    void aMissingMicrophoneIsToldOnceInVoiceDetection() {
        ready(VoiceInputMode.VOICE_DETECTION);
        voice.tick(ALICE, false);
        for (int i = 0; i < 5; i++) {
            helper.events.add("ERROR MICROPHONE");
            voice.tick(ALICE, false);
        }

        assertEquals(List.of("DETECT_ON"), helper.sent);
        assertEquals(1, notices.size());
    }

    @Test
    void voiceDetectionTriesTheMicrophoneAgainInTheNextConversation() {
        ready(VoiceInputMode.VOICE_DETECTION);
        voice.tick(ALICE, false);
        helper.events.add("ERROR MICROPHONE");
        voice.tick(ALICE, false);

        voice.tick(null, false);
        voice.tick(ALICE, false);

        assertEquals(List.of("DETECT_ON", "FLUSH", "DETECT_ON"), helper.sent);
    }

    @Test
    void aMissingMicrophoneIsToldOnceWhileTheKeyIsHeld() {
        ready(VoiceInputMode.PUSH_TO_TALK);
        voice.tick(ALICE, true);
        helper.events.add("ERROR MICROPHONE");
        voice.tick(ALICE, true);
        voice.tick(ALICE, true);
        voice.tick(ALICE, true);

        assertEquals(List.of("PUSH_START"), helper.sent);
        assertEquals(1, notices.size());
    }

    @Test
    void aModelErrorIsToldEvenWhenTheProgramHasAlreadyExited() {
        voice.setMode(VoiceInputMode.PUSH_TO_TALK);
        helper.events.add("ERROR MODEL");
        helper.alive = false;

        voice.tick(ALICE, false);

        assertEquals(1, notices.size());
        assertTrue(notices.get(0).contains("helper.log"));
    }

    @Test
    void aProgramThatNeverGetsReadyIsGivenUpOn() {
        voice.setMode(VoiceInputMode.PUSH_TO_TALK);
        now = VoiceInput.READY_TIMEOUT_MILLIS - 1;
        voice.tick(ALICE, false);
        assertEquals(VoiceInput.Status.LOADING, voice.status());

        now = VoiceInput.READY_TIMEOUT_MILLIS + 1;
        voice.tick(ALICE, false);

        assertTrue(helper.stopped);
        assertEquals(VoiceInput.Status.FAILED, voice.status());
        assertEquals(1, notices.size());
    }

    @Test
    void phrasesHeardWhileSheIsReplyingWaitAndGoTogether() {
        ready(VoiceInputMode.VOICE_DETECTION);
        busy = true;
        helper.events.add("TEXT I need wood.");
        helper.events.add("TEXT Can you chop some?");
        voice.tick(ALICE, false);
        assertTrue(delivered.isEmpty());

        busy = false;
        voice.tick(ALICE, false);

        assertEquals(List.of("I need wood. Can you chop some?"), delivered);
    }

    @Test
    void waitingPhrasesAreDroppedWhenTheConversationEnds() {
        ready(VoiceInputMode.VOICE_DETECTION);
        busy = true;
        helper.events.add("TEXT I need wood.");
        voice.tick(ALICE, false);

        busy = false;
        voice.tick(null, false);
        voice.tick(ALICE, false);

        assertTrue(delivered.isEmpty());
    }

    @Test
    void leavingTheConversationWhileHoldingTheKeyIsNotScoldedFor() {
        ready(VoiceInputMode.PUSH_TO_TALK);
        voice.tick(ALICE, true);

        voice.tick(null, true);
        voice.tick(null, true);

        assertTrue(notices.isEmpty());
    }

    @Test
    void theLastProblemIsKeptForTheSettingsScreen() {
        unavailable = "missing silero_vad.onnx";

        voice.setMode(VoiceInputMode.PUSH_TO_TALK);

        assertEquals("missing silero_vad.onnx", voice.problem());
    }

    @Test
    void switchingStraightToAnotherConversationDropsWhatWasSaidToTheFirst() {
        ready(VoiceInputMode.VOICE_DETECTION);
        voice.tick(ALICE, false);
        busy = true;
        helper.events.add("TEXT for Alice only");
        voice.tick(ALICE, false);

        busy = false;
        voice.tick(BOB, false);
        // Still being transcribed when the switch happened: it belongs to Alice.
        helper.events.add("TEXT also for Alice");
        voice.tick(BOB, false);

        assertTrue(delivered.isEmpty());
        assertEquals(List.of("DETECT_ON", "FLUSH"), helper.sent);
    }

    @Test
    void afterTheProgramConfirmsTheFlushTheNewConversationHearsAgain() {
        ready(VoiceInputMode.VOICE_DETECTION);
        voice.tick(ALICE, false);
        voice.tick(BOB, false);

        helper.events.add("FLUSHED");
        helper.events.add("TEXT hello Bob");
        voice.tick(BOB, false);

        assertEquals(List.of("hello Bob"), delivered);
    }

    @Test
    void leavingAConversationFlushesItToo() {
        ready(VoiceInputMode.PUSH_TO_TALK);
        voice.tick(ALICE, true);

        voice.tick(null, false);
        helper.events.add("TEXT late");
        voice.tick(BOB, false);

        assertTrue(delivered.isEmpty());
        assertEquals(List.of("PUSH_START", "PUSH_END", "FLUSH"), helper.sent);
    }

    @Test
    void whatDoesNotFitOneMessageIsToldNotSilentlyCut() {
        ready(VoiceInputMode.VOICE_DETECTION);
        busy = true;
        helper.events.add("TEXT " + "a".repeat(200));
        helper.events.add("TEXT " + "b".repeat(200));
        voice.tick(ALICE, false);

        assertEquals(1, notices.size());
    }

    private void ready(VoiceInputMode mode) {
        voice.setMode(mode);
        helper.events.add("READY");
        voice.tick(null, false);
        helper.sent.clear();
        notices.clear();
    }

    private static final class FakeHelper implements VoiceInput.Helper {
        final List<String> sent = new ArrayList<>();
        final List<String> events = new ArrayList<>();
        boolean alive = true;
        boolean stopped;

        @Override
        public void send(String command) {
            sent.add(command);
        }

        @Override
        public List<String> drainEvents() {
            List<String> drained = List.copyOf(events);
            events.clear();
            return drained;
        }

        @Override
        public boolean alive() {
            return alive && !stopped;
        }

        @Override
        public void stop() {
            stopped = true;
        }
    }
}
