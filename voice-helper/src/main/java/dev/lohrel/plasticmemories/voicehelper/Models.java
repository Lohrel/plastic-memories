package dev.lohrel.plasticmemories.voicehelper;

import com.k2fsa.sherpa.onnx.OfflineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig;
import com.k2fsa.sherpa.onnx.OfflineRecognizer;
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig;
import com.k2fsa.sherpa.onnx.OfflineStream;
import com.k2fsa.sherpa.onnx.SileroVadModelConfig;
import com.k2fsa.sherpa.onnx.SpeechSegment;
import com.k2fsa.sherpa.onnx.Vad;
import com.k2fsa.sherpa.onnx.VadModelConfig;
import java.nio.file.Files;
import java.nio.file.Path;

/** The two models: Moonshine tiny turns a phrase into text, Silero finds where phrases start and end. */
final class Models {
    /** Measured: two threads transcribe as fast as four, at half the CPU. */
    private static final int RECOGNIZER_THREADS = 2;

    private Models() {
    }

    static OfflineRecognizer recognizer(Path folder) {
        Path model = folder.resolve("speech-to-text");
        OfflineMoonshineModelConfig moonshine = OfflineMoonshineModelConfig.builder()
                .setEncoder(existing(model.resolve("encoder_model.ort")))
                .setMergedDecoder(existing(model.resolve("decoder_model_merged.ort")))
                .build();
        OfflineModelConfig config = OfflineModelConfig.builder()
                .setMoonshine(moonshine)
                .setTokens(existing(model.resolve("tokens.txt")))
                .setNumThreads(RECOGNIZER_THREADS)
                // On by default: prints the whole configuration, file paths included, to the log.
                .setDebug(false)
                .build();
        return new OfflineRecognizer(OfflineRecognizerConfig.builder().setOfflineModelConfig(config).build());
    }

    static String transcribe(OfflineRecognizer recognizer, float[] samples) {
        OfflineStream stream = recognizer.createStream();
        try {
            stream.acceptWaveform(samples, Listener.SAMPLE_RATE);
            recognizer.decode(stream);
            return recognizer.getResult(stream).getText();
        } finally {
            stream.release();
        }
    }

    static Listener.Detector detector(Path folder) {
        SileroVadModelConfig silero = SileroVadModelConfig.builder()
                .setModel(existing(folder.resolve("silero_vad.onnx")))
                .setThreshold(0.5f)
                // Half a second of quiet ends a phrase; under a quarter second is a cough, not speech.
                .setMinSilenceDuration(0.5f)
                .setMinSpeechDuration(0.25f)
                .setMaxSpeechDuration(20f)
                .setWindowSize(512)
                .build();
        Vad vad = new Vad(VadModelConfig.builder()
                .setSileroVadModelConfig(silero)
                .setSampleRate(Listener.SAMPLE_RATE)
                .setNumThreads(1)
                .setDebug(false)
                .build());
        return new Listener.Detector() {
            @Override
            public void accept(float[] samples) {
                vad.acceptWaveform(samples);
            }

            @Override
            public float[] nextPhrase() {
                if (vad.empty()) {
                    return null;
                }
                SpeechSegment segment = vad.front();
                vad.pop();
                return segment.getSamples();
            }

            @Override
            public boolean hearing() {
                return vad.isSpeechDetected();
            }

            @Override
            public void reset() {
                vad.clear();
                vad.reset();
            }
        };
    }

    // sherpa-onnx crashes the process on some missing files instead of failing, so check first.
    private static String existing(Path file) {
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("missing " + file.getFileName());
        }
        return file.toAbsolutePath().toString();
    }
}
