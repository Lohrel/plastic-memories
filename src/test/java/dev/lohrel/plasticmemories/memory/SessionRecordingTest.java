package dev.lohrel.plasticmemories.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class SessionRecordingTest {
    @TempDir
    Path directory;

    private final Instant now = Instant.parse("2026-09-25T20:15:03Z");

    @Test
    void recordsNothingUntilThePlayerTurnsItOn() throws Exception {
        SessionRecording recording = new SessionRecording(directory);

        assertFalse(recording.active());
        recording.record("Kagura", "hi!", "*waves* Hello!", "NONE");

        assertFalse(Files.exists(directory) && Files.list(directory).findAny().isPresent());
    }

    @Test
    void writesEachExchangeAsOneJsonLineToAnOwnerOnlyFile() throws Exception {
        SessionRecording recording = new SessionRecording(directory);

        Path file = recording.start(now);
        recording.record("Kagura", "hi!", "*waves* Hello, Lohrel-san!", "NONE");
        recording.record("Kagura", "follow me", "*nods* Right behind you.", "FOLLOW");

        List<String> lines = Files.readAllLines(file);
        assertEquals(2, lines.size());
        JsonObject first = JsonParser.parseString(lines.get(0)).getAsJsonObject();
        assertEquals("Kagura", first.get("npc").getAsString());
        assertEquals("hi!", first.get("player").getAsString());
        assertEquals("*waves* Hello, Lohrel-san!", first.get("reply").getAsString());
        assertEquals("NONE", first.get("decision").getAsString());
        assertTrue(file.getFileName().toString().startsWith("session-2026-09-25"), file.toString());
        if (Files.getFileStore(file).supportsFileAttributeView("posix")) {
            assertEquals(Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
                    Files.getPosixFilePermissions(file));
            assertEquals(Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE,
                    PosixFilePermission.OWNER_EXECUTE), Files.getPosixFilePermissions(file.getParent()));
        }
    }

    /** ADR 028: a line the models disagreed on is noted, with what the LLM chose, for review as data. */
    @Test
    void aDisputedLineNotesWhatTheLlmChose() throws Exception {
        SessionRecording recording = new SessionRecording(directory);
        Path file = recording.start(now);

        recording.record("Kagura", "let's sit", "*sits* Fine.", "SIT", true, java.util.Optional.of("SIT"));
        recording.record("Kagura", "hmm", "Hm?", "NONE", true, java.util.Optional.empty());
        recording.record("Kagura", "hello", "Hi!", "NONE");

        List<String> lines = Files.readAllLines(file);
        JsonObject chosen = JsonParser.parseString(lines.get(0)).getAsJsonObject();
        JsonObject unanswered = JsonParser.parseString(lines.get(1)).getAsJsonObject();
        JsonObject agreed = JsonParser.parseString(lines.get(2)).getAsJsonObject();
        assertTrue(chosen.get("disputed").getAsBoolean());
        assertEquals("SIT", chosen.get("llm").getAsString());
        assertTrue(unanswered.get("disputed").getAsBoolean());
        assertFalse(unanswered.has("llm"));
        // Optional fields: an undisputed line reads as every line before them did.
        assertFalse(agreed.has("disputed") || agreed.has("llm"));
    }

    /** ADR 031: the gesture her reply ended with is noted beside it, for v15's data; optional like the rest. */
    @Test
    void herGestureIsNotedWhenSheMadeOne() throws Exception {
        SessionRecording recording = new SessionRecording(directory);
        Path file = recording.start(now);

        recording.record("Kagura", "hi!", "Hello!", "NONE", false, java.util.Optional.empty(),
                java.util.Optional.of("wave"), List.of("wave"), java.util.Optional.of("WAVE"));
        recording.record("Kagura", "hug?", "Come here.", "NONE", false, java.util.Optional.empty(),
                java.util.Optional.empty(), List.of("grin"), java.util.Optional.empty());
        recording.record("Kagura", "ok", "Fine.", "NONE", false, java.util.Optional.empty(),
                java.util.Optional.empty(), List.of(), java.util.Optional.empty());

        List<String> lines = Files.readAllLines(file);
        JsonObject waved = JsonParser.parseString(lines.get(0)).getAsJsonObject();
        JsonObject offList = JsonParser.parseString(lines.get(1)).getAsJsonObject();
        JsonObject plain = JsonParser.parseString(lines.get(2)).getAsJsonObject();
        assertEquals("wave", waved.get("gesture").getAsString());
        // Review, 2026-11-29: what her tag started is noted, so the data tells a gesture from an action.
        assertEquals("WAVE", waved.get("started").getAsString());
        // A tag off the list is no gesture, but what the model wrote is kept for v15.
        assertFalse(offList.has("gesture"));
        assertEquals("grin", offList.getAsJsonArray("tags").get(0).getAsString());
        assertFalse(plain.has("gesture") || plain.has("tags") || plain.has("started"));
    }

    @Test
    void anUnwritableFolderIsFoundWhenRecordingStarts() throws Exception {
        Path blocked = directory.resolve("taken");
        Files.writeString(blocked, "a file where the folder should be");
        SessionRecording recording = new SessionRecording(blocked);

        assertThrows(IOException.class, () -> recording.start(now));
        assertFalse(recording.active());
    }

    @Test
    void stopsWhenTurnedOff() throws Exception {
        SessionRecording recording = new SessionRecording(directory);
        Path file = recording.start(now);
        recording.record("Kagura", "hi!", "Hello!", "NONE");

        recording.stop();
        recording.record("Kagura", "bye", "Goodbye!", "NONE");

        assertFalse(recording.active());
        assertEquals(1, Files.readAllLines(file).size());
    }
}
