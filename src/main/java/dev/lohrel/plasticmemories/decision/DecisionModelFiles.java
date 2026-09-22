package dev.lohrel.plasticmemories.decision;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Where the optional decision model lives: {@code config/plastic_memories/decision-model/}. The
 * model is a download rather than JAR content, so everything here copes with it being absent, in
 * which case the mod falls back to the built-in rules engine.
 */
public final class DecisionModelFiles {
    public static final String MODEL_FILE = "model.onnx";
    public static final String TOKENIZER_FILE = "tokenizer.json";

    private final Path directory;

    public DecisionModelFiles(Path directory) {
        this.directory = Objects.requireNonNull(directory, "directory");
    }

    public Path model() {
        return directory.resolve(MODEL_FILE);
    }

    public Path tokenizer() {
        return directory.resolve(TOKENIZER_FILE);
    }

    /** Both files present and non-empty. Their contents are checked when the model is loaded. */
    public boolean installed() {
        return isReadable(model()) && isReadable(tokenizer());
    }

    /** Whether the runtime libraries are on the classpath at all (they ship with the model). */
    public static boolean runtimeAvailable() {
        return classPresent("ai.onnxruntime.OrtEnvironment")
                && classPresent("ai.djl.huggingface.tokenizers.HuggingFaceTokenizer");
    }

    private static boolean classPresent(String name) {
        try {
            Class.forName(name, false, DecisionModelFiles.class.getClassLoader());
            return true;
        } catch (ClassNotFoundException | LinkageError absent) {
            return false;
        }
    }

    private static boolean isReadable(Path file) {
        try {
            return Files.isRegularFile(file) && Files.size(file) > 0;
        } catch (Exception exception) {
            return false;
        }
    }
}
