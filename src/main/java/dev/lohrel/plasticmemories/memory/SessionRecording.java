package dev.lohrel.plasticmemories.memory;

import com.google.gson.JsonObject;
import dev.lohrel.plasticmemories.storage.PrivateJsonFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * The player's own recording of their conversations, for training the decision models (ADR 024):
 * each exchange, the player's line, her reply and what the models decided, as one JSON line in an
 * owner-only file on this computer. Off until the player turns it on, and off again when the game
 * closes. Nothing here is sent anywhere or written to the log.
 */
public final class SessionRecording {
    private static final DateTimeFormatter FILE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH-mm-ss").withZone(ZoneOffset.UTC);

    private final Path directory;
    private Optional<Path> file = Optional.empty();

    public SessionRecording(Path directory) {
        this.directory = directory;
    }

    public synchronized boolean active() {
        return file.isPresent();
    }

    /**
     * Creates the file now, so a folder that cannot be written to is found here rather than at every
     * exchange after it.
     *
     * @return the file this recording writes to
     */
    public synchronized Path start(Instant now) throws IOException {
        Path started = directory.resolve("session-" + FILE_TIME.format(now) + ".jsonl");
        PrivateJsonFile.createPrivateDirectory(directory);
        if (Files.notExists(started)) {
            PrivateJsonFile.createOwnerOnly(started);
        }
        file = Optional.of(started);
        return started;
    }

    public synchronized void stop() {
        file = Optional.empty();
    }

    /** @param decision the skill the models chose; NONE for nothing asked, BEYOND for what she cannot do */
    public synchronized void record(String npc, String player, String reply, String decision) throws IOException {
        if (file.isEmpty()) {
            return;
        }
        JsonObject line = new JsonObject();
        line.addProperty("npc", npc);
        line.addProperty("player", player);
        line.addProperty("reply", reply);
        line.addProperty("decision", decision);
        PrivateJsonFile.appendLine(file.get(), line.toString());
    }
}
