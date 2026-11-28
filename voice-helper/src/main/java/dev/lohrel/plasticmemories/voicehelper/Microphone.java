package dev.lohrel.plasticmemories.voicehelper;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;

/** The default microphone, read as 16 kHz mono samples, which is what both models want. */
final class Microphone implements AutoCloseable {
    /** Rates tried in order. Most devices offer 16 kHz; the others are resampled down. */
    private static final float[] RATES = {16_000f, 48_000f, 44_100f};

    private final TargetDataLine line;
    private final float rate;
    private byte[] buffer = new byte[0];

    private Microphone(TargetDataLine line, float rate) {
        this.line = line;
        this.rate = rate;
    }

    static Microphone open() throws LineUnavailableException {
        LineUnavailableException last = null;
        for (float rate : RATES) {
            AudioFormat format = new AudioFormat(rate, 16, 1, true, false);
            try {
                TargetDataLine line = AudioSystem.getTargetDataLine(format);
                // Half a second of buffer: enough to ride out a busy moment without dropping sound.
                line.open(format, (int) rate);
                line.start();
                return new Microphone(line, rate);
            } catch (LineUnavailableException | IllegalArgumentException unsupported) {
                last = unsupported instanceof LineUnavailableException unavailable
                        ? unavailable : new LineUnavailableException(unsupported.getMessage());
            }
        }
        throw last;
    }

    /** About 32 ms of sound at 16 kHz; blocks until it has been recorded. */
    float[] read() {
        int frames = Math.round(512 * rate / Listener.SAMPLE_RATE);
        if (buffer.length != frames * 2) {
            buffer = new byte[frames * 2];
        }
        int got = line.read(buffer, 0, buffer.length) / 2;
        if (got == 0) {
            return new float[0];
        }
        float[] samples = new float[got];
        for (int i = 0; i < got; i++) {
            samples[i] = (short) ((buffer[2 * i] & 0xff) | (buffer[2 * i + 1] << 8)) / 32768f;
        }
        // A short read at 44.1 or 48 kHz can resample to nothing; one sample is not "the device is gone".
        float[] out = rate == Listener.SAMPLE_RATE ? samples : resample(samples, rate);
        return out.length == 0 ? new float[1] : out;
    }

    /** Plain linear resampling: good enough for speech recognition, which cares little above 8 kHz. */
    static float[] resample(float[] samples, float from) {
        // In floating point: samples x rate overflows an int after about three seconds of 44.1 kHz sound.
        int length = (int) ((double) samples.length * Listener.SAMPLE_RATE / from);
        float[] out = new float[length];
        double step = from / Listener.SAMPLE_RATE;
        for (int i = 0; i < length; i++) {
            double position = i * step;
            int left = (int) position;
            int right = Math.min(left + 1, samples.length - 1);
            double weight = position - left;
            out[i] = (float) (samples[left] * (1 - weight) + samples[right] * weight);
        }
        return out;
    }

    @Override
    public void close() {
        line.stop();
        line.close();
    }
}
