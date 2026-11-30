package dev.lohrel.plasticmemories.memory;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.lohrel.plasticmemories.storage.PrivateJsonFile;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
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

    /** @param decision the skill decided on (the LLM's, when it settled a dispute); NONE for nothing asked, BEYOND for what she cannot do */
    public synchronized void record(String npc, String player, String reply, String decision) throws IOException {
        record(npc, player, reply, decision, false, Optional.empty());
    }

    /**
     * @param disputed the models disagreed whether anything was asked, so the reply LLM was asked (ADR 028)
     * @param llm      what it chose, when it gave a usable answer
     */
    public synchronized void record(String npc, String player, String reply, String decision, boolean disputed,
                                    Optional<String> llm) throws IOException {
        record(npc, player, reply, decision, disputed, llm, Optional.empty(), List.of(), Optional.empty());
    }

    /**
     * @param gesture the gesture her tag named, when it was on the list (ADR 031)
     * @param tags    every tag she wrote, as written, on the list or not: what the model wrote is kept
     * @param started the skill her tag started, so the data tells a gesture from an action
     */
    public synchronized void record(String npc, String player, String reply, String decision, boolean disputed,
                                    Optional<String> llm, Optional<String> gesture, List<String> tags,
                                    Optional<String> started) throws IOException {
        record(npc, player, reply, decision, disputed, llm, gesture, tags, started, Optional.empty(), "");
    }

    /**
     * @param server what the server answered the skill asked for (STARTED, FAILED, ...), when one was
     * @param facts  what her reply was told of it (why it failed, a meal, ADR 033 §3), when anything
     */
    public synchronized void record(String npc, String player, String reply, String decision, boolean disputed,
                                    Optional<String> llm, Optional<String> gesture, List<String> tags,
                                    Optional<String> started, Optional<String> server, String facts)
            throws IOException {
        if (file.isEmpty()) {
            return;
        }
        JsonObject line = new JsonObject();
        line.addProperty("npc", npc);
        line.addProperty("player", player);
        line.addProperty("reply", reply);
        line.addProperty("decision", decision);
        // Written only when there was a dispute: optional fields, so older recordings read the same.
        if (disputed) {
            line.addProperty("disputed", true);
            llm.ifPresent(chosen -> line.addProperty("llm", chosen));
        }
        gesture.ifPresent(tag -> line.addProperty("gesture", tag));
        if (!tags.isEmpty()) {
            JsonArray written = new JsonArray();
            tags.forEach(written::add);
            line.add("tags", written);
        }
        started.ifPresent(skill -> line.addProperty("started", skill));
        server.ifPresent(kind -> line.addProperty("server", kind));
        if (!facts.isEmpty()) {
            line.addProperty("facts", facts);
        }
        PrivateJsonFile.appendLine(file.get(), line.toString());
    }
}
