package dev.lohrel.plasticmemories.appearance;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.Occasion;
import dev.lohrel.plasticmemories.npc.Outfit;
import dev.lohrel.plasticmemories.npc.OutfitSlot;
import dev.lohrel.plasticmemories.npc.PartPixels;
import dev.lohrel.plasticmemories.storage.PrivateJsonFile;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * wardrobe.json (ADR 032 §5-7): the player's items, saved outfits and saved looks, private to this
 * computer. The items' pictures are the PNG files in the appearance folders; this index gives each a
 * lasting id, so a renamed or redrawn item is still the same item, and remembers the pictures it had.
 * Saved outfits and looks name their items, so they wear each one's newest picture. Fields and entries
 * this build cannot read are written back as they were.
 *
 * <p>Call {@link #sync} with what is on disk before reading items, saved outfits or saved looks: it
 * also adopts presets.json's looks the first time.
 */
public final class Wardrobe {
    private static final int FORMAT_VERSION = 1;
    private static final long MAX_FILE_BYTES = 4_194_304;
    public static final int MAX_NAME = 40;
    public static final int MAX_SAVED = 256;
    /** Enough to bring back NPCs dressed many edits ago; older pictures are forgotten. */
    private static final int MAX_REPLACED = 32;

    /** A part file in one of the appearance folders, as found there. */
    public record Found(ItemKind kind, String name, String pixels) {
    }

    /** One occasion's slots kept under a name, with the items its drawn parts are. */
    public record SavedOutfit(String name, Outfit outfit, Map<OutfitSlot, String> items) {
    }

    /**
     * A whole look kept under a name, with the items its drawn parts are, keyed "SKIN", "EYES" or
     * occasion and slot ("EVERYDAY.TOP").
     */
    public record SavedLook(String name, NpcAppearance look, Map<String, String> items) {
    }

    private final Path file;
    private final AppearancePresets presets;

    public Wardrobe(Path file, AppearancePresets presets) {
        this.file = Objects.requireNonNull(file, "file");
        this.presets = Objects.requireNonNull(presets, "presets");
    }

    // Items.

    /**
     * Brings the index in line with the files: a new file is a new item, a file whose picture changed is
     * the same item redrawn, a file gone is an item gone. Returns the items in the order found.
     */
    public synchronized List<WardrobeItem> sync(List<Found> onDisk) {
        return sync(onDisk, Set.of());
    }

    /**
     * The same, where the folders of {@code readInPart} could not be listed in full: their items not
     * found are kept, not taken for gone.
     */
    public synchronized List<WardrobeItem> sync(List<Found> onDisk, Set<ItemKind> readInPart) {
        JsonObject root = load();
        JsonArray stored = array(root, "items");
        JsonArray kept = new JsonArray();
        Set<JsonObject> matched = new HashSet<>();
        List<WardrobeItem> items = new ArrayList<>();
        boolean changed = false;
        for (Found found : onDisk) {
            JsonObject raw = find(stored, found.kind(), found.name());
            if (raw == null) {
                raw = new JsonObject();
                raw.addProperty("id", UUID.randomUUID().toString());
                raw.addProperty("kind", found.kind().folder);
                raw.addProperty("name", found.name());
                raw.addProperty("pixels", found.pixels());
                raw.add("replaced", new JsonArray());
                changed = true;
            } else if (!found.pixels().equals(text(raw, "pixels"))) {
                List<String> replaced = strings(raw, "replaced");
                replaced.remove(text(raw, "pixels"));
                replaced.remove(found.pixels());
                replaced.add(text(raw, "pixels"));
                while (replaced.size() > MAX_REPLACED) {
                    replaced.removeFirst();
                }
                raw.add("replaced", toArray(replaced));
                raw.addProperty("pixels", found.pixels());
                changed = true;
            }
            kept.add(raw);
            matched.add(raw);
            item(raw).ifPresent(items::add);
        }
        for (JsonElement element : stored) {
            // Kept: what this build cannot read (a newer build's kind), and items of a folder read in part.
            Optional<WardrobeItem> item = element.isJsonObject() ? item(element.getAsJsonObject()) : Optional.empty();
            boolean unread = item.isEmpty() || readInPart.contains(item.get().kind());
            if (unread && !(element.isJsonObject() && matched.contains(element.getAsJsonObject()))) {
                kept.add(element);
                item.ifPresent(items::add);
            }
        }
        changed |= kept.size() != stored.size();
        root.add("items", kept);
        if (!root.has("adoptedPresets") || !root.get("adoptedPresets").getAsBoolean()) {
            adoptPresets(root, items);
            changed = true;
        }
        if (changed) {
            try {
                save(root);
            } catch (IOException failure) {
                // The items are still right for now; written next time, when the disk lets it.
            }
        }
        return items;
    }

    /** Keeps an item's id across a rename: call it after renaming the file, before the next sync. */
    public synchronized void renamed(ItemKind kind, String from, String to) {
        JsonObject root = load();
        JsonArray items = array(root, "items");
        JsonObject raw = find(items, kind, from);
        if (raw != null) {
            // A part the rename replaced is gone: its entry would otherwise be taken for the renamed one.
            JsonObject replaced = find(items, kind, to);
            while (replaced != null && replaced != raw) {
                items.remove(replaced);
                replaced = find(items, kind, to);
            }
            raw.addProperty("name", to);
            try {
                save(root);
            } catch (IOException failure) {
                // Unwritten, the renamed file is found as a new item: its id is lost, nothing else.
            }
        }
    }

    public synchronized List<WardrobeItem> items() {
        return itemsOf(load());
    }

    /** The item this part is, now or in an earlier picture. */
    public synchronized Optional<WardrobeItem> itemWearing(String part) {
        List<WardrobeItem> items = itemsOf(load());
        return items.stream().filter(item -> item.pixels().equals(part)).findFirst()
                .or(() -> items.stream().filter(item -> item.wears(part)).findFirst());
    }

    /** The items this look wears an older picture of: offered for updating when her wardrobe opens. */
    public synchronized List<WardrobeItem> outdatedIn(NpcAppearance look) {
        List<WardrobeItem> items = itemsOf(load());
        return look.partsByPlace().values().stream().map(part -> newerThan(items, part))
                .flatMap(Optional::stream).distinct().toList();
    }

    /** The look with every outdated item in its newest picture. */
    public synchronized NpcAppearance upToDate(NpcAppearance look) {
        List<WardrobeItem> items = itemsOf(load());
        return look.replaceParts(part -> newerThan(items, part).map(WardrobeItem::pixels).orElse(part));
    }

    /**
     * The item that was redrawn from this picture; none when some item wears it now (a copy made before
     * the redraw is its own item, and not behind).
     */
    private static Optional<WardrobeItem> newerThan(List<WardrobeItem> items, String part) {
        if (items.stream().anyMatch(item -> item.pixels().equals(part))) {
            return Optional.empty();
        }
        return items.stream().filter(item -> item.wears(part)).findFirst();
    }

    // Saved outfits.

    public synchronized List<SavedOutfit> outfits() {
        List<SavedOutfit> outfits = new ArrayList<>();
        for (JsonElement element : array(load(), "outfits")) {
            savedOutfit(element).ifPresent(outfits::add);
        }
        return outfits;
    }

    /** What the saved outfit wears now: each of its items in its newest picture. */
    public synchronized Outfit outfit(SavedOutfit saved) {
        Map<String, WardrobeItem> byId = byId(itemsOf(load()));
        Outfit outfit = saved.outfit();
        for (Map.Entry<OutfitSlot, String> entry : saved.items().entrySet()) {
            WardrobeItem item = byId.get(entry.getValue());
            if (item != null) {
                outfit = outfit.with(entry.getKey(), item.pixels());
            }
        }
        return outfit;
    }

    /** Keeps the outfit under the name, replacing one of the same name (the caller asks first). */
    public synchronized void saveOutfit(String name, Outfit outfit) throws IOException {
        JsonObject root = load();
        List<WardrobeItem> items = itemsOf(root);
        JsonObject raw = new JsonObject();
        raw.addProperty("name", checkedName(name));
        raw.add("outfit", outfitJson(outfit));
        JsonObject refs = new JsonObject();
        outfit.parts().forEach((slot, part) -> itemNow(items, part).ifPresent(id -> refs.addProperty(slot.name(), id)));
        raw.add("items", refs);
        put(root, "outfits", raw);
        save(root);
    }

    public synchronized boolean outfitExists(String name) {
        return indexOf(array(load(), "outfits"), name) >= 0;
    }

    public synchronized void renameOutfit(String from, String to) throws IOException {
        rename("outfits", from, to);
    }

    public synchronized void deleteOutfit(String name) throws IOException {
        delete("outfits", name);
    }

    // Saved looks.

    public synchronized List<SavedLook> looks() {
        List<SavedLook> looks = new ArrayList<>();
        for (JsonElement element : array(load(), "looks")) {
            savedLook(element).ifPresent(looks::add);
        }
        return looks;
    }

    /** What the saved look wears now: each of its items in its newest picture. */
    public synchronized NpcAppearance look(SavedLook saved) {
        Map<String, WardrobeItem> byId = byId(itemsOf(load()));
        NpcAppearance look = saved.look();
        for (Map.Entry<String, String> entry : saved.items().entrySet()) {
            WardrobeItem item = byId.get(entry.getValue());
            if (item != null) {
                look = look.withPartAt(entry.getKey(), item.pixels());
            }
        }
        return look;
    }

    /** Keeps the whole look under the name, replacing one of the same name (the caller asks first). */
    public synchronized void saveLook(String name, NpcAppearance look) throws IOException {
        JsonObject root = load();
        put(root, "looks", lookJson(checkedName(name), look, itemsOf(root)));
        save(root);
    }

    /** Whether saving under this name has room: replacing a saved look always does. */
    public synchronized boolean canSaveLook(String name) {
        JsonArray looks = array(load(), "looks");
        return indexOf(looks, name == null ? "" : name) >= 0 || looks.size() < MAX_SAVED;
    }

    public synchronized boolean lookExists(String name) {
        return indexOf(array(load(), "looks"), name) >= 0;
    }

    public synchronized void renameLook(String from, String to) throws IOException {
        rename("looks", from, to);
    }

    public synchronized void deleteLook(String name) throws IOException {
        delete("looks", name);
    }

    // Reading and writing.

    /** presets.json's looks become saved looks, once: deleting one later does not bring it back. */
    private void adoptPresets(JsonObject root, List<WardrobeItem> items) {
        JsonArray looks = array(root, "looks");
        for (AppearancePreset preset : presets.list()) {
            if (indexOf(looks, preset.name()) < 0) {
                looks.add(lookJson(preset.name(), preset.look(), items));
            }
        }
        root.add("looks", looks);
        root.addProperty("adoptedPresets", true);
    }

    private static JsonObject lookJson(String name, NpcAppearance look, List<WardrobeItem> items) {
        JsonObject raw = new JsonObject();
        raw.addProperty("name", name);
        JsonObject lookJson = new JsonObject();
        AppearancePresets.write(lookJson, look);
        raw.add("look", lookJson);
        JsonObject refs = new JsonObject();
        look.partsByPlace().forEach((at, part) -> itemNow(items, part).ifPresent(id -> refs.addProperty(at, id)));
        raw.add("items", refs);
        return raw;
    }

    /** The item whose picture this drawn part is now; only those are followed when it is redrawn. */
    private static Optional<String> itemNow(List<WardrobeItem> items, String part) {
        if (!PartPixels.isDrawnId(part)) {
            return Optional.empty();
        }
        return items.stream().filter(item -> item.pixels().equals(part)).map(WardrobeItem::id).findFirst();
    }

    private static JsonObject outfitJson(Outfit outfit) {
        JsonObject json = new JsonObject();
        outfit.parts().forEach((slot, part) -> json.addProperty(slot.name(), part));
        return json;
    }

    private static Optional<SavedOutfit> savedOutfit(JsonElement element) {
        try {
            JsonObject raw = element.getAsJsonObject();
            EnumMap<OutfitSlot, String> parts = new EnumMap<>(OutfitSlot.class);
            EnumMap<OutfitSlot, String> items = new EnumMap<>(OutfitSlot.class);
            JsonObject outfit = raw.getAsJsonObject("outfit");
            JsonObject refs = raw.has("items") ? raw.getAsJsonObject("items") : new JsonObject();
            for (OutfitSlot slot : OutfitSlot.values()) {
                parts.put(slot, text(outfit, slot.name()));
                if (refs.has(slot.name())) {
                    items.put(slot, refs.get(slot.name()).getAsString());
                }
            }
            return Optional.of(new SavedOutfit(validName(raw), new Outfit(parts), items));
        } catch (RuntimeException unreadable) {
            // Kept in the file as it is, just not offered.
            return Optional.empty();
        }
    }

    private static Optional<SavedLook> savedLook(JsonElement element) {
        try {
            JsonObject raw = element.getAsJsonObject();
            Map<String, String> items = new LinkedHashMap<>();
            if (raw.has("items")) {
                raw.getAsJsonObject("items").entrySet().forEach(entry -> items.put(entry.getKey(),
                        entry.getValue().getAsString()));
            }
            return Optional.of(new SavedLook(validName(raw), AppearancePresets.read(raw.getAsJsonObject("look")), items));
        } catch (RuntimeException unreadable) {
            return Optional.empty();
        }
    }

    private static String validName(JsonObject raw) {
        String name = raw.get("name").getAsString().strip();
        if (name.isEmpty() || name.length() > MAX_NAME) {
            throw new IllegalArgumentException("not a name");
        }
        return name;
    }

    private static String checkedName(String name) {
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty() || trimmed.length() > MAX_NAME) {
            throw new IllegalArgumentException("A name is 1 to " + MAX_NAME + " characters.");
        }
        return trimmed;
    }

    /** Adds the entry, or puts it in the place of the one with its name (whatever the capitals). */
    private static void put(JsonObject root, String list, JsonObject entry) {
        JsonArray entries = array(root, list);
        int at = indexOf(entries, entry.get("name").getAsString());
        if (at >= 0) {
            entries.set(at, entry);
        } else {
            if (entries.size() >= MAX_SAVED) {
                throw new IllegalArgumentException("Too many saved; delete one first.");
            }
            entries.add(entry);
        }
        root.add(list, entries);
    }

    private void rename(String list, String from, String to) throws IOException {
        String trimmed = checkedName(to);
        JsonObject root = load();
        JsonArray entries = array(root, list);
        int at = indexOf(entries, from == null ? "" : from.strip());
        if (at < 0) {
            throw new IllegalArgumentException("\"" + from + "\" is not there any more.");
        }
        int clash = indexOf(entries, trimmed);
        if (clash >= 0 && clash != at) {
            throw new IllegalArgumentException("\"" + trimmed + "\" exists already.");
        }
        entries.get(at).getAsJsonObject().addProperty("name", trimmed);
        save(root);
    }

    private void delete(String list, String name) throws IOException {
        JsonObject root = load();
        JsonArray entries = array(root, list);
        int at = indexOf(entries, name == null ? "" : name.strip());
        if (at >= 0) {
            entries.remove(at);
            save(root);
        }
    }

    private static int indexOf(JsonArray entries, String name) {
        String wanted = name.strip().toLowerCase(Locale.ROOT);
        for (int i = 0; i < entries.size(); i++) {
            JsonElement entry = entries.get(i);
            if (entry.isJsonObject() && entry.getAsJsonObject().has("name")
                    && entry.getAsJsonObject().get("name").getAsString().strip().toLowerCase(Locale.ROOT).equals(wanted)) {
                return i;
            }
        }
        return -1;
    }

    private static JsonObject find(JsonArray items, ItemKind kind, String name) {
        for (JsonElement element : items) {
            if (element.isJsonObject() && kind.folder.equals(text(element.getAsJsonObject(), "kind"))
                    && name.equals(text(element.getAsJsonObject(), "name"))) {
                return element.getAsJsonObject();
            }
        }
        return null;
    }

    private static List<WardrobeItem> itemsOf(JsonObject root) {
        List<WardrobeItem> items = new ArrayList<>();
        for (JsonElement element : array(root, "items")) {
            if (element.isJsonObject()) {
                item(element.getAsJsonObject()).ifPresent(items::add);
            }
        }
        return items;
    }

    private static Optional<WardrobeItem> item(JsonObject raw) {
        try {
            Optional<ItemKind> kind = ItemKind.byFolder(text(raw, "kind"));
            String id = text(raw, "id");
            if (kind.isEmpty() || id.isEmpty()) {
                return Optional.empty();
            }
            return Optional.of(new WardrobeItem(id, kind.get(), text(raw, "name"), text(raw, "pixels"),
                    strings(raw, "replaced")));
        } catch (RuntimeException unreadable) {
            return Optional.empty();
        }
    }

    private static Map<String, WardrobeItem> byId(List<WardrobeItem> items) {
        Map<String, WardrobeItem> byId = new LinkedHashMap<>();
        items.forEach(item -> byId.put(item.id(), item));
        return byId;
    }

    private JsonObject load() {
        return PrivateJsonFile.read(file, MAX_FILE_BYTES, json -> {
            PrivateJsonFile.requireVersion(json, FORMAT_VERSION);
            return json;
        }).orElseGet(() -> {
            JsonObject fresh = new JsonObject();
            fresh.addProperty("version", FORMAT_VERSION);
            return fresh;
        });
    }

    private void save(JsonObject root) throws IOException {
        PrivateJsonFile.write(file, root.toString());
    }

    private static JsonArray array(JsonObject root, String name) {
        return root.has(name) && root.get(name).isJsonArray() ? root.getAsJsonArray(name) : new JsonArray();
    }

    private static String text(JsonObject json, String field) {
        return json.has(field) && json.get(field).isJsonPrimitive() ? json.get(field).getAsString() : "";
    }

    private static List<String> strings(JsonObject json, String field) {
        List<String> values = new ArrayList<>();
        for (JsonElement element : array(json, field)) {
            values.add(element.getAsString());
        }
        return values;
    }

    private static JsonArray toArray(List<String> values) {
        JsonArray array = new JsonArray();
        values.forEach(array::add);
        return array;
    }
}
