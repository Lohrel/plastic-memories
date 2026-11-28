package dev.lohrel.plasticmemories.client.voice;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class VoiceHelperProcessTest {
    @TempDir
    Path directory;

    @Test
    void eachVersionOfTheProgramGetsItsOwnFileSoARunningOneIsNeverReplaced() throws Exception {
        Path folder = directory.resolve("voice");

        Path first = VoiceHelperProcess.unpack(() -> new ByteArrayInputStream(new byte[] {1, 2}), folder);
        Path again = VoiceHelperProcess.unpack(() -> new ByteArrayInputStream(new byte[] {1, 2}), folder);
        Path second = VoiceHelperProcess.unpack(() -> new ByteArrayInputStream(new byte[] {3}), folder);

        assertEquals(first, again);
        assertArrayEquals(new byte[] {3}, Files.readAllBytes(second));
        assertFalse(Files.exists(first), "the old version is cleared away when nothing holds it");
        try (var files = Files.list(folder)) {
            assertEquals(List.of(second), files.toList());
        }
    }

    @Test
    void missingFilesAreNamedBeforeAnythingStarts() {
        var failure = org.junit.jupiter.api.Assertions.assertThrows(VoiceInput.Unavailable.class,
                () -> VoiceHelperProcess.start(new VoiceFiles(directory), () -> null));

        assertTrue(failure.getMessage().contains("silero_vad.onnx"));
    }

    @Test
    void theProgramRunsWithTheGamesJavaAndItsOwnLibraries() {
        List<String> command = VoiceHelperProcess.command(new VoiceFiles(directory), directory.resolve("voice-helper-abc.jar"));

        assertTrue(command.get(0).startsWith(System.getProperty("java.home")));
        assertTrue(command.contains("-Dsherpa_onnx.native.path=" + directory.resolve("native").toAbsolutePath()));
        assertTrue(command.contains(directory.resolve("voice-helper-abc.jar").toAbsolutePath().toString()));
        assertEquals(VoiceHelperProcess.MAIN_CLASS, command.get(command.size() - 2));
    }

    /**
     * Starts the real program against installed files: set PLASTIC_MEMORIES_VOICE_DIR to a voice folder
     * (native/, speech-to-text/, silero_vad.onnx). Skipped otherwise.
     */
    @Test
    void theRealProgramLoadsItsModelsAndQuits() throws Exception {
        String installed = System.getenv("PLASTIC_MEMORIES_VOICE_DIR");
        assumeTrue(installed != null && !installed.isBlank(), "no voice folder installed");
        Path folder = directory.resolve("voice");
        Files.createDirectories(folder);
        for (String name : List.of("native", "speech-to-text", "silero_vad.onnx")) {
            Files.createSymbolicLink(folder.resolve(name), Path.of(installed).resolve(name).toAbsolutePath());
        }

        VoiceHelperProcess helper = VoiceHelperProcess.start(new VoiceFiles(folder),
                () -> getClass().getResourceAsStream(VoiceHelperProcess.RESOURCE));
        List<String> events = new ArrayList<>();
        long deadline = System.currentTimeMillis() + 15_000;
        while (!events.contains("READY") && helper.alive() && System.currentTimeMillis() < deadline) {
            events.addAll(helper.drainEvents());
            Thread.sleep(50);
        }
        helper.stop();

        assertTrue(events.contains("READY"), "events: " + events + ", log: " + Files.readString(folder.resolve("helper.log")));
        Thread.sleep(2_500);
        assertFalse(helper.alive());
    }
}
