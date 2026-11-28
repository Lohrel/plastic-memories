package dev.lohrel.plasticmemories.voicehelper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.Test;

final class ListenerTest {
    private static final int RATE = Listener.SAMPLE_RATE;

    private final FakeDetector detector = new FakeDetector();
    private final Listener listener = new Listener(detector);

    @Test
    void pushToTalkHandsOverEverythingSaidWhileHeld() {
        listener.pushStart();
        listener.accept(samples(RATE / 2, 0.1f));
        listener.accept(samples(RATE / 2, 0.2f));
        List<float[]> phrases = listener.pushEnd();

        assertEquals(1, phrases.size());
        assertEquals(RATE, phrases.get(0).length);
        assertEquals(0.2f, phrases.get(0)[RATE - 1]);
    }

    @Test
    void aTapIsNotAPhrase() {
        listener.pushStart();
        listener.accept(samples(RATE / 10, 0.1f));

        assertTrue(listener.pushEnd().isEmpty());
    }

    @Test
    void pushToTalkStopsRecordingAtTheLimit() {
        listener.pushStart();
        for (int second = 0; second < Listener.MAX_PUSH_SECONDS + 5; second++) {
            listener.accept(samples(RATE, 0.1f));
        }

        assertEquals(Listener.MAX_PUSH_SECONDS * RATE, listener.pushEnd().get(0).length);
    }

    @Test
    void soundIsIgnoredWhenNotListening() {
        listener.accept(samples(RATE, 0.1f));
        listener.pushStart();

        assertTrue(listener.pushEnd().isEmpty());
        assertTrue(detector.fed.isEmpty());
    }

    @Test
    void voiceDetectionHandsOverEachPhraseTheDetectorFinds() {
        listener.detectOn();
        detector.phrases.add(samples(RATE, 0.3f));
        List<float[]> phrases = listener.accept(samples(512, 0.1f));

        assertEquals(1, detector.fed.size());
        assertEquals(1, phrases.size());
        assertEquals(RATE, phrases.get(0).length);
    }

    @Test
    void turningVoiceDetectionOffForgetsHalfAPhrase() {
        listener.detectOn();
        listener.detectOff();
        listener.accept(samples(512, 0.1f));

        assertTrue(detector.reset);
        assertTrue(detector.fed.isEmpty());
    }

    @Test
    void pushToTalkPausesVoiceDetection() {
        listener.detectOn();
        listener.pushStart();
        listener.accept(samples(RATE, 0.1f));

        assertTrue(detector.fed.isEmpty());
        assertEquals(1, listener.pushEnd().size());
    }

    @Test
    void aFlushDropsWhatIsBeingRecordedButKeepsVoiceDetectionOn() {
        listener.detectOn();
        listener.pushStart();
        listener.accept(samples(RATE, 0.1f));

        listener.flush();

        assertTrue(listener.pushEnd().isEmpty());
        assertTrue(detector.reset);
        assertTrue(listener.listening());
    }

    private static float[] samples(int count, float value) {
        float[] samples = new float[count];
        java.util.Arrays.fill(samples, value);
        return samples;
    }

    private static final class FakeDetector implements Listener.Detector {
        final List<float[]> fed = new ArrayList<>();
        final Deque<float[]> phrases = new ArrayDeque<>();
        boolean reset;

        @Override
        public void accept(float[] samples) {
            fed.add(samples);
        }

        @Override
        public float[] nextPhrase() {
            return phrases.poll();
        }

        @Override
        public boolean hearing() {
            return false;
        }

        @Override
        public void reset() {
            reset = true;
        }
    }
}
