package dev.lohrel.plasticmemories.decision;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * The binaries ONNX Runtime and the tokenizer need, kept in {@code native/} beside the model.
 *
 * <p>The mod carries their Java classes but not their binaries: those are around 35 MB for one
 * platform and six platforms ship in the published jars. Both libraries look inside their own jar
 * first and give up when they find nothing there, so both are pointed at this folder instead. ONNX
 * Runtime wants the folder; DJL wants the tokenizer file itself.
 */
public final class DecisionNativeLibraries {
    /** Where ONNX Runtime looks for {@code libonnxruntime} and its JNI half. */
    static final String ONNX_PROPERTY = "onnxruntime.native.path";
    /** DJL's own override, read as a system property or an environment variable. */
    static final String TOKENIZER_PROPERTY = "RUST_LIBRARY_PATH";
    /** Nothing here is ever downloaded by DJL: the mod hands it the file or does without. */
    static final String OFFLINE_PROPERTY = "ai.djl.offline";

    private final Path directory;

    public DecisionNativeLibraries(Path directory) {
        this.directory = Objects.requireNonNull(directory, "directory");
    }

    public Path directory() {
        return directory;
    }

    /** The file names this platform needs, in the order the libraries load them. */
    public static List<String> requiredNames() {
        return requiredNames(System.getProperty("os.name", ""));
    }

    static List<String> requiredNames(String osName) {
        List<String> names = new ArrayList<>(List.of(
                System.mapLibraryName("onnxruntime"),
                System.mapLibraryName("onnxruntime4j_jni")));
        if (osName.toLowerCase(Locale.ROOT).startsWith("windows")) {
            // The tokenizer is built with MinGW, so on Windows it drags in three runtime DLLs that
            // DJL loads from the same folder before the tokenizer itself.
            names.add("libwinpthread-1.dll");
            names.add("libgcc_s_seh-1.dll");
            names.add("libstdc++-6.dll");
        }
        names.add(System.mapLibraryName("tokenizers"));
        return List.copyOf(names);
    }

    /** Which of the required files are not there, so the player can be told what is missing. */
    public List<String> missing() {
        List<String> missing = new ArrayList<>();
        for (String name : requiredNames()) {
            Path file = directory.resolve(name);
            if (!Files.isRegularFile(file)) {
                missing.add(name);
            }
        }
        return List.copyOf(missing);
    }

    public boolean installed() {
        return missing().isEmpty();
    }

    /**
     * Tells both libraries where to look. Must run before anything touches them, because each one
     * finds its binary once, in a static initialiser, and remembers the answer for the run.
     */
    public void apply() {
        properties().forEach((key, value) -> {
            // A player who set these themselves, or a launcher that did, keeps the last word. DJL
            // reads its own override from the environment as well, and a property would shadow it.
            if (System.getProperty(key) == null && System.getenv(key) == null) {
                System.setProperty(key, value);
            }
        });
    }

    Map<String, String> properties() {
        Map<String, String> properties = new LinkedHashMap<>();
        properties.put(ONNX_PROPERTY, directory.toAbsolutePath().toString());
        properties.put(TOKENIZER_PROPERTY,
                directory.resolve(System.mapLibraryName("tokenizers")).toAbsolutePath().toString());
        properties.put(OFFLINE_PROPERTY, "true");
        return properties;
    }
}
