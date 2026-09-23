package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class DecisionNativeLibrariesTest {
    private final Map<String, String> savedProperties = new HashMap<>();

    @TempDir
    Path folder;

    @AfterEach
    void restoreProperties() {
        savedProperties.forEach((key, value) -> {
            if (value == null) {
                System.clearProperty(key);
            } else {
                System.setProperty(key, value);
            }
        });
    }

    @Test
    void anEmptyFolderIsMissingEverythingTheRuntimeNeeds() {
        DecisionNativeLibraries libraries = new DecisionNativeLibraries(folder);

        assertFalse(libraries.installed());
        assertEquals(DecisionNativeLibraries.requiredNames(), libraries.missing());
    }

    @Test
    void oneMissingBinaryIsStillNotInstalled() throws IOException {
        List<String> required = DecisionNativeLibraries.requiredNames();
        for (String name : required.subList(0, required.size() - 1)) {
            Files.writeString(folder.resolve(name), "binary");
        }
        DecisionNativeLibraries libraries = new DecisionNativeLibraries(folder);

        assertFalse(libraries.installed());
        assertEquals(List.of(required.getLast()), libraries.missing());
    }

    @Test
    void everyBinaryPresentMeansInstalled() throws IOException {
        for (String name : DecisionNativeLibraries.requiredNames()) {
            Files.writeString(folder.resolve(name), "binary");
        }

        assertTrue(new DecisionNativeLibraries(folder).installed());
    }

    /** Windows needs the three MinGW runtime DLLs the tokenizer was built against. */
    @Test
    void windowsNeedsTheCompilerRuntimeAsWell() {
        List<String> windows = DecisionNativeLibraries.requiredNames("Windows 11");
        List<String> linux = DecisionNativeLibraries.requiredNames("Linux");

        assertTrue(windows.contains("libstdc++-6.dll"));
        assertFalse(linux.contains("libstdc++-6.dll"));
        assertEquals(linux.size() + 3, windows.size());
    }

    @Test
    void onnxRuntimeGetsTheFolderAndTheTokenizerGetsItsFile() {
        Map<String, String> properties = new DecisionNativeLibraries(folder).properties();

        assertEquals(folder.toAbsolutePath().toString(), properties.get(DecisionNativeLibraries.ONNX_PROPERTY));
        assertEquals(folder.resolve(System.mapLibraryName("tokenizers")).toAbsolutePath().toString(),
                properties.get(DecisionNativeLibraries.TOKENIZER_PROPERTY));
        assertEquals("true", properties.get(DecisionNativeLibraries.OFFLINE_PROPERTY));
    }

    @Test
    void aPropertyTheLauncherAlreadySetIsLeftAlone() {
        // These are JVM-wide, and any test that opened a model has already set them, so the
        // starting state is set up here rather than assumed.
        remember(DecisionNativeLibraries.ONNX_PROPERTY);
        remember(DecisionNativeLibraries.TOKENIZER_PROPERTY);
        remember(DecisionNativeLibraries.OFFLINE_PROPERTY);
        System.clearProperty(DecisionNativeLibraries.TOKENIZER_PROPERTY);
        System.clearProperty(DecisionNativeLibraries.OFFLINE_PROPERTY);
        System.setProperty(DecisionNativeLibraries.ONNX_PROPERTY, "/somewhere/else");

        new DecisionNativeLibraries(folder).apply();

        assertEquals("/somewhere/else", System.getProperty(DecisionNativeLibraries.ONNX_PROPERTY));
        assertEquals(folder.resolve(System.mapLibraryName("tokenizers")).toAbsolutePath().toString(),
                System.getProperty(DecisionNativeLibraries.TOKENIZER_PROPERTY));
    }

    private void remember(String key) {
        savedProperties.put(key, System.getProperty(key));
    }
}
