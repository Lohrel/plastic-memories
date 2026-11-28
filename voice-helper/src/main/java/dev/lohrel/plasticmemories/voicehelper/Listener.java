package dev.lohrel.plasticmemories.voicehelper;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides which microphone sound becomes a phrase to transcribe: everything said while push to talk is
 * held, or each phrase the voice detector finds. Sound arriving at any other time is dropped.
 */
final class Listener {
    static final int SAMPLE_RATE = 16_000;
    static final int MAX_PUSH_SECONDS = 30;
    /** Shorter than this is a tap of the key, not speech. */
    private static final int MIN_PUSH_SAMPLES = SAMPLE_RATE / 4;

    /** The voice detector, behind an interface so the rules here can be tested without a model. */
    interface Detector {
        void accept(float[] samples);

        /** The next finished phrase, or null. */
        float[] nextPhrase();

        boolean hearing();

        void reset();
    }

    private final Detector detector;
    private boolean detecting;
    private float[] pushed;
    private int pushedLength;

    Listener(Detector detector) {
        this.detector = detector;
    }

    /** Whether the microphone needs to be open. */
    synchronized boolean listening() {
        return pushed != null || detecting;
    }

    synchronized boolean hearing() {
        return pushed == null && detecting && detector.hearing();
    }

    synchronized void pushStart() {
        pushed = new float[SAMPLE_RATE * 2];
        pushedLength = 0;
    }

    /** What was said while the key was held: one phrase, or none for a tap. */
    synchronized List<float[]> pushEnd() {
        float[] phrase = pushed;
        int length = pushedLength;
        pushed = null;
        pushedLength = 0;
        if (phrase == null || length < MIN_PUSH_SAMPLES) {
            return List.of();
        }
        return List.of(java.util.Arrays.copyOf(phrase, length));
    }

    /** Drops the recording in progress and any half-heard phrase; voice detection stays on. */
    synchronized void flush() {
        if (pushed != null) {
            pushStart();
        }
        detector.reset();
    }

    synchronized void detectOn() {
        detecting = true;
    }

    synchronized void detectOff() {
        detecting = false;
        detector.reset();
    }

    /** Takes the next piece of microphone sound and returns any phrases it finished. */
    synchronized List<float[]> accept(float[] samples) {
        if (pushed != null) {
            // Push to talk wins over voice detection: the player chose this moment.
            int room = MAX_PUSH_SECONDS * SAMPLE_RATE - pushedLength;
            int take = Math.min(room, samples.length);
            if (pushedLength + take > pushed.length) {
                pushed = java.util.Arrays.copyOf(pushed,
                        Math.min(MAX_PUSH_SECONDS * SAMPLE_RATE, Math.max(pushed.length * 2, pushedLength + take)));
            }
            System.arraycopy(samples, 0, pushed, pushedLength, take);
            pushedLength += take;
            return List.of();
        }
        if (!detecting) {
            return List.of();
        }
        detector.accept(samples);
        List<float[]> phrases = new ArrayList<>();
        for (float[] phrase = detector.nextPhrase(); phrase != null; phrase = detector.nextPhrase()) {
            phrases.add(phrase);
        }
        return phrases;
    }
}
