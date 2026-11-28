package dev.lohrel.plasticmemories.client.voice;

import com.google.gson.JsonObject;
import dev.lohrel.plasticmemories.storage.PrivateJsonFile;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;

/** Reads and writes voice.json: which way, if any, the player speaks to her. */
public final class VoiceSettingsStore {
    private static final int FORMAT_VERSION = 1;
    private static final long MAX_FILE_BYTES = 4_096;
    private static final Set<String> KNOWN_FIELDS = Set.of("version", "mode");

    private final Path file;

    public VoiceSettingsStore(Path file) {
        this.file = file;
    }

    /** Off when the file is missing, unreadable, or names a mode this build doesn't know. */
    public VoiceInputMode load() {
        return PrivateJsonFile.read(file, MAX_FILE_BYTES, VoiceSettingsStore::parse).orElse(VoiceInputMode.OFF);
    }

    public void save(VoiceInputMode mode) throws IOException {
        JsonObject json = new JsonObject();
        json.addProperty("version", FORMAT_VERSION);
        json.addProperty("mode", mode.name());
        // Keep fields a newer build wrote, so downgrading and saving doesn't strip them.
        PrivateJsonFile.read(file, MAX_FILE_BYTES, existing -> existing).ifPresent(existing -> {
            for (String key : existing.keySet()) {
                if (!KNOWN_FIELDS.contains(key)) {
                    json.add(key, existing.get(key));
                }
            }
        });
        PrivateJsonFile.write(file, json.toString());
    }

    private static VoiceInputMode parse(JsonObject json) {
        PrivateJsonFile.requireVersion(json, FORMAT_VERSION);
        try {
            return VoiceInputMode.valueOf(json.get("mode").getAsString());
        } catch (RuntimeException unknown) {
            return VoiceInputMode.OFF;
        }
    }
}
