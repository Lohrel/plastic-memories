package dev.lohrel.plasticmemories.client.voice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class VoiceFilesTest {
    @TempDir
    Path directory;

    @Test
    void eachPlatformNeedsItsOwnLibraries() {
        assertTrue(VoiceFiles.requiredFiles("Linux").containsAll(
                List.of("native/libsherpa-onnx-jni.so", "native/libonnxruntime.so")));
        assertTrue(VoiceFiles.requiredFiles("Windows 11").containsAll(
                List.of("native/sherpa-onnx-jni.dll", "native/onnxruntime.dll")));
        assertTrue(VoiceFiles.requiredFiles("Mac OS X").containsAll(
                List.of("native/libsherpa-onnx-jni.dylib", "native/libonnxruntime.dylib")));
    }

    @Test
    void everyPlatformNeedsBothModels() {
        assertTrue(VoiceFiles.requiredFiles("Linux").containsAll(List.of(
                "speech-to-text/encoder_model.ort",
                "speech-to-text/decoder_model_merged.ort",
                "speech-to-text/tokens.txt",
                "silero_vad.onnx")));
    }

    @Test
    void namesWhatIsMissing() throws Exception {
        VoiceFiles files = new VoiceFiles(directory, "Linux");
        for (String name : VoiceFiles.requiredFiles("Linux")) {
            Path file = directory.resolve(name);
            Files.createDirectories(file.getParent());
            Files.writeString(file, "x");
        }
        Files.delete(directory.resolve("silero_vad.onnx"));
        Files.writeString(directory.resolve("speech-to-text/tokens.txt"), "");

        assertEquals(List.of("speech-to-text/tokens.txt", "silero_vad.onnx"), files.missing());
    }
}
