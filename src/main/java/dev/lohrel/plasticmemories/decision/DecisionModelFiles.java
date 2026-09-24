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
    public static final String NATIVE_DIRECTORY = "native";
    /** The first stage, which decides what kind of thing was asked for. Optional. */
    public static final String COARSE_FILE = "coarse.onnx";
    /** The router, which picks the group of skills (ADR 014). Optional; used with the first stage. */
    public static final String ROUTE_FILE = "route.onnx";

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

    public Path coarse() {
        return directory.resolve(COARSE_FILE);
    }

    public Path route() {
        return directory.resolve(ROUTE_FILE);
    }

    /** Whether the router is installed. With the first stage, the full cascade runs. */
    public boolean hasRoute() {
        return isReadable(route());
    }

    /** Whether the first stage is installed. Without it the skill model answers on its own. */
    public boolean hasCoarse() {
        return isReadable(coarse());
    }

    /** The platform binaries the runtime needs, which are downloaded with the model. */
    public DecisionNativeLibraries natives() {
        return new DecisionNativeLibraries(directory.resolve(NATIVE_DIRECTORY));
    }

    /** Both files present and non-empty. Their contents are checked when the model is loaded. */
    public boolean installed() {
        return isReadable(model()) && isReadable(tokenizer());
    }

    /** Whether the runtime classes are on the classpath at all; they are nested inside the mod. */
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
