package dev.lohrel.plasticmemories.voicehelper;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class MicrophoneTest {
    @Test
    void resamplingKeepsTheLengthOfLongRecordings() {
        float[] tenSeconds = new float[48_000 * 10];

        assertEquals(Listener.SAMPLE_RATE * 10, Microphone.resample(tenSeconds, 48_000f).length);
    }

    @Test
    void resamplingKeepsTheSignal() {
        float[] ramp = new float[48];
        for (int i = 0; i < ramp.length; i++) {
            ramp[i] = i;
        }

        float[] down = Microphone.resample(ramp, 48_000f);

        assertEquals(16, down.length);
        assertEquals(3f, down[1], 1e-4);
    }
}
