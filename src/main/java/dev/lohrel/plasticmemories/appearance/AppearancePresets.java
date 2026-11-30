package dev.lohrel.plasticmemories.appearance;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.Occasion;
import dev.lohrel.plasticmemories.npc.Outfit;
import dev.lohrel.plasticmemories.npc.OutfitSlot;
import dev.lohrel.plasticmemories.storage.PrivateJsonFile;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * presets.json: the player's saved looks (ADR 018), private to this computer. Presets and fields
 * this build cannot read are written back as they were, so an older build never strips them.
 */
public final class AppearancePresets {
    private static final int FORMAT_VERSION = 1;
    private static final long MAX_FILE_BYTES = 1_048_576;
    public static final int MAX_PRESETS = 256;
    public static final int MAX_NAME = 40;
    private static final Set<String> KNOWN_FIELDS = Set.of("version", "presets");

    private final Path file;

    public AppearancePresets(Path file) {
        this.file = Objects.requireNonNull(file, "file");
    }

    public synchronized List<AppearancePreset> list() {
        return load().presets().stream().map(Stored::preset).filter(Objects::nonNull).toList();
    }

    /** Saves the look under the name, replacing a preset of the same name. */
    public synchronized void save(String name, NpcAppearance look) throws IOException {
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty() || trimmed.length() > MAX_NAME) {
            throw new IllegalArgumentException("A preset name is 1 to " + MAX_NAME + " characters.");
        }
        State state = load();
        List<Stored> presets = new ArrayList<>(state.presets());
        int existing = indexOf(presets, trimmed);
        if (existing < 0 && presets.size() >= MAX_PRESETS) {
            throw new IllegalArgumentException("Too many presets.");
        }
        JsonObject raw = existing >= 0 ? presets.get(existing).raw().deepCopy() : new JsonObject();
        raw.addProperty("name", trimmed);
        JsonObject lookJson = raw.has("look") && raw.get("look").isJsonObject()
                ? raw.getAsJsonObject("look") : new JsonObject();
        write(lookJson, look);
        raw.add("look", lookJson);
        Stored stored = new Stored(raw, new AppearancePreset(trimmed, look));
        if (existing >= 0) {
            presets.set(existing, stored);
        } else {
            presets.add(stored);
        }
        save(new State(presets, state.extras()));
    }

    /** Whether a preset has this name, whatever its capitals: saving under it would replace that one. */
    public synchronized boolean exists(String name) {
        return indexOf(load().presets(), name == null ? "" : name.strip()) >= 0;
    }

    /** Gives a preset a new name, in its place in the list; never over another preset. */
    public synchronized void rename(String from, String to) throws IOException {
        String trimmed = to == null ? "" : to.strip();
        if (trimmed.isEmpty() || trimmed.length() > MAX_NAME) {
            throw new IllegalArgumentException("A preset name is 1 to " + MAX_NAME + " characters.");
        }
        State state = load();
        List<Stored> presets = new ArrayList<>(state.presets());
        int at = indexOf(presets, from == null ? "" : from.strip());
        if (at < 0) {
            throw new IllegalArgumentException("\"" + from + "\" is not there any more.");
        }
        int clash = indexOf(presets, trimmed);
        if (clash >= 0 && clash != at) {
            throw new IllegalArgumentException("\"" + trimmed + "\" exists already.");
        }
        Stored old = presets.get(at);
        JsonObject raw = old.raw().deepCopy();
        raw.addProperty("name", trimmed);
        presets.set(at, new Stored(raw, new AppearancePreset(trimmed, old.preset().look())));
        save(new State(presets, state.extras()));
    }

    public synchronized void delete(String name) throws IOException {
        State state = load();
        List<Stored> presets = new ArrayList<>(state.presets());
        int at = indexOf(presets, name == null ? "" : name.strip());
        if (at >= 0) {
            presets.remove(at);
            save(new State(presets, state.extras()));
        }
    }

    private static int indexOf(List<Stored> presets, String name) {
        for (int i = 0; i < presets.size(); i++) {
            if (presets.get(i).preset() != null
                    && presets.get(i).preset().name().toLowerCase(Locale.ROOT).equals(name.toLowerCase(Locale.ROOT))) {
                return i;
            }
        }
        return -1;
    }

    private State load() {
        return PrivateJsonFile.read(file, MAX_FILE_BYTES, AppearancePresets::parse)
                .orElseGet(() -> new State(List.of(), new JsonObject()));
    }

    private static State parse(JsonObject json) {
        PrivateJsonFile.requireVersion(json, FORMAT_VERSION);
        List<Stored> presets = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray("presets")) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject raw = element.getAsJsonObject();
            AppearancePreset preset;
            try {
                String name = raw.get("name").getAsString().strip();
                preset = name.isEmpty() || name.length() > MAX_NAME ? null
                        : new AppearancePreset(name, read(raw.getAsJsonObject("look")));
            } catch (RuntimeException unreadable) {
                // Kept and written back unchanged, just not offered.
                preset = null;
            }
            presets.add(new Stored(raw, preset));
        }
        JsonObject extras = new JsonObject();
        json.keySet().stream().filter(key -> !KNOWN_FIELDS.contains(key)).forEach(key -> extras.add(key, json.get(key)));
        return new State(presets, extras);
    }

    private void save(State state) throws IOException {
        JsonObject json = new JsonObject();
        json.addProperty("version", FORMAT_VERSION);
        JsonArray presets = new JsonArray();
        state.presets().forEach(stored -> presets.add(stored.raw()));
        json.add("presets", presets);
        state.extras().entrySet().forEach(extra -> json.add(extra.getKey(), extra.getValue()));
        PrivateJsonFile.write(file, json.toString());
    }

    private static void write(JsonObject json, NpcAppearance look) {
        json.addProperty("height", look.height());
        json.addProperty("build", look.build());
        json.addProperty("skin", look.skin());
        json.addProperty("eyes", look.eyes());
        json.addProperty("hair", look.hair());
        json.addProperty("clothes", look.olderBuildsClothes());
        json.addProperty("slimArms", look.slimArms());
        json.addProperty("chest", look.chest());
        json.addProperty("chestSize", look.chestSize());
        json.addProperty("sex", look.sex().name());
        json.addProperty("bathwear", look.bathwear());
        // Every outfit (ADR 032); the fields above stay for an older build, which reads only them.
        JsonObject outfits = new JsonObject();
        look.outfits().forEach((occasion, outfit) -> {
            JsonObject slots = new JsonObject();
            outfit.parts().forEach((slot, part) -> slots.addProperty(slot.name(), part));
            outfits.add(occasion.name(), slots);
        });
        json.add("outfits", outfits);
    }

    /** Missing fields take the default's value; NpcAppearance checks the rest. */
    private static NpcAppearance read(JsonObject json) {
        NpcAppearance d = NpcAppearance.DEFAULT;
        NpcAppearance.Sex sex = NpcAppearance.Sex.UNSPECIFIED;
        if (json.has("sex")) {
            for (NpcAppearance.Sex candidate : NpcAppearance.Sex.values()) {
                if (candidate.name().equals(json.get("sex").getAsString())) {
                    sex = candidate;
                }
            }
        }
        NpcAppearance look = new NpcAppearance(
                json.has("height") ? json.get("height").getAsFloat() : d.height(),
                json.has("build") ? json.get("build").getAsFloat() : d.build(),
                text(json, "skin"), text(json, "eyes"), text(json, "hair"), text(json, "clothes"),
                json.has("slimArms") && json.get("slimArms").getAsBoolean(),
                json.has("chest") && json.get("chest").getAsBoolean(),
                json.has("chestSize") ? json.get("chestSize").getAsFloat() : d.chestSize(),
                sex, text(json, "bathwear"));
        if (!json.has("outfits")) {
            return look;
        }
        // Saved with outfits (ADR 032): they say it all; the one-clothes-layer fields are only for older builds.
        EnumMap<Occasion, Outfit> outfits = new EnumMap<>(Occasion.class);
        JsonObject all = json.getAsJsonObject("outfits");
        for (Occasion occasion : Occasion.values()) {
            if (all.has(occasion.name()) && all.get(occasion.name()).isJsonObject()) {
                JsonObject slots = all.getAsJsonObject(occasion.name());
                EnumMap<OutfitSlot, String> parts = new EnumMap<>(OutfitSlot.class);
                for (OutfitSlot slot : OutfitSlot.values()) {
                    parts.put(slot, text(slots, slot.name()));
                }
                outfits.put(occasion, new Outfit(parts));
            }
        }
        NpcAppearance withOutfits = new NpcAppearance(look.height(), look.build(), look.skin(), look.eyes(),
                look.slimArms(), look.chest(), look.chestSize(), look.sex(), outfits);
        // An older build saving over this preset rewrote only the fields above and left the outfits as they
        // were: where those fields now say something else, that change was made later, and wins.
        if (!look.hair().equals(withOutfits.hair())) {
            withOutfits = withOutfits.withHair(look.hair());
        }
        if (!look.clothes().equals(withOutfits.olderBuildsClothes())) {
            withOutfits = withOutfits.withClothes(look.clothes());
        }
        if (!look.bathwear().equals(withOutfits.bathwear())) {
            withOutfits = withOutfits.withBathwear(look.bathwear());
        }
        return withOutfits;
    }

    private static String text(JsonObject json, String field) {
        return json.has(field) ? json.get(field).getAsString() : "";
    }

    /** A preset as stored, with its parsed form, or null if this build cannot read it. */
    private record Stored(JsonObject raw, AppearancePreset preset) {
    }

    private record State(List<Stored> presets, JsonObject extras) {
    }
}
