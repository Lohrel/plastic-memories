package dev.lohrel.plasticmemories.client.voice;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What speech to text needs in {@code config/plastic_memories/voice/} (ADR 030): sherpa-onnx's library
 * with its own ONNX Runtime, the Moonshine model and the Silero voice detector. The speech program itself
 * is unpacked here from the mod jar, one file per version.
 */
public final class VoiceFiles {
    static final String NATIVE_DIRECTORY = "native";
    /** The speech program's own messages; never what it heard. */
    static final String LOG = "helper.log";

    private final Path folder;
    private final String osName;

    public VoiceFiles(Path folder) {
        this(folder, System.getProperty("os.name", ""));
    }

    VoiceFiles(Path folder, String osName) {
        this.folder = folder;
        this.osName = osName;
    }

    public Path folder() {
        return folder;
    }

    Path nativeDirectory() {
        return folder.resolve(NATIVE_DIRECTORY);
    }

    Path log() {
        return folder.resolve(LOG);
    }

    static List<String> requiredFiles(String osName) {
        String os = osName.toLowerCase(Locale.ROOT);
        String prefix = os.startsWith("windows") ? "" : "lib";
        String suffix = os.startsWith("windows") ? ".dll" : os.startsWith("mac") ? ".dylib" : ".so";
        return List.of(
                NATIVE_DIRECTORY + "/" + prefix + "sherpa-onnx-jni" + suffix,
                NATIVE_DIRECTORY + "/" + prefix + "onnxruntime" + suffix,
                "speech-to-text/encoder_model.ort",
                "speech-to-text/decoder_model_merged.ort",
                "speech-to-text/tokens.txt",
                "silero_vad.onnx");
    }

    /** The required files that are absent or empty, so the player can be told exactly what to add. */
    public List<String> missing() {
        List<String> missing = new ArrayList<>();
        for (String name : requiredFiles(osName)) {
            Path file = folder.resolve(name);
            try {
                if (!Files.isRegularFile(file) || Files.size(file) == 0) {
                    missing.add(name);
                }
            } catch (Exception unreadable) {
                missing.add(name);
            }
        }
        return List.copyOf(missing);
    }
}
