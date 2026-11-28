package dev.lohrel.plasticmemories.client.voice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class VoiceSettingsStoreTest {
    @TempDir
    Path directory;

    @Test
    void speechToTextIsOffUntilTurnedOn() {
        assertEquals(VoiceInputMode.OFF, new VoiceSettingsStore(directory.resolve("voice.json")).load());
    }

    @Test
    void remembersTheChosenMode() throws Exception {
        VoiceSettingsStore store = new VoiceSettingsStore(directory.resolve("voice.json"));

        store.save(VoiceInputMode.VOICE_DETECTION);

        assertEquals(VoiceInputMode.VOICE_DETECTION, store.load());
    }

    @Test
    void anUnknownModeMeansOff() throws Exception {
        Path file = directory.resolve("voice.json");
        Files.writeString(file, "{\"version\":1,\"mode\":\"TELEPATHY\"}");

        assertEquals(VoiceInputMode.OFF, new VoiceSettingsStore(file).load());
    }

    @Test
    void keepsFieldsANewerBuildWrote() throws Exception {
        Path file = directory.resolve("voice.json");
        Files.writeString(file, "{\"version\":1,\"mode\":\"OFF\",\"wakeWord\":\"Isla\"}");

        new VoiceSettingsStore(file).save(VoiceInputMode.PUSH_TO_TALK);

        assertTrue(Files.readString(file).contains("\"wakeWord\":\"Isla\""));
    }

    @Test
    void unreadableSettingsAreSetAsideInsteadOfBeingOverwritten() throws Exception {
        Path file = directory.resolve("voice.json");
        Files.writeString(file, "{\"version\":99}");
        VoiceSettingsStore store = new VoiceSettingsStore(file);

        assertEquals(VoiceInputMode.OFF, store.load());
        store.save(VoiceInputMode.PUSH_TO_TALK);

        try (var files = Files.list(directory)) {
            assertTrue(files.anyMatch(path -> path.getFileName().toString().startsWith("voice.json.unreadable-")));
        }
    }

    // Frozen copy of the v1 file format. Never edit the fixture: if this breaks, add a migration.
    @Test
    void version1FilesStillLoad() throws Exception {
        Path file = directory.resolve("voice.json");
        try (var fixture = getClass().getResourceAsStream("/compat/voice_v1.json")) {
            Files.write(file, fixture.readAllBytes());
        }

        assertEquals(VoiceInputMode.PUSH_TO_TALK, new VoiceSettingsStore(file).load());
    }
}
