package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.npc.PartPixels;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;

/**
 * The world's drawn parts (ADR 018), by name. Each part's name is checked against its pixels when it
 * is stored and when it is loaded, so a damaged part is never served; it is kept and written back,
 * like anything else this build cannot read.
 *
 * <p>The store knows which NPCs wear each part. A part nobody wears gives up its place when a limit
 * is reached, and an operator can clear them all; a worn part is never removed.
 *
 * <p>Format version 1: {Version, Parts: {name: {Pixels, Uploader, Created, Wearers: [uuid...]}}}.
 * Unknown fields at either level are carried through. A newer version is written back as it was and
 * refuses changes, but its parts are still served: each is checked against its name, whatever the format.
 */
public final class NpcPartStore {
    public static final int FORMAT_VERSION = 1;
    public static final int PER_PLAYER = 256;
    public static final int PER_WORLD = 4096;
    /**
     * A part uploaded this recently is never freed for another: a look's parts are uploaded one after
     * the other and only claimed when the look arrives, a few ticks later. Ten seconds is plenty.
     */
    public static final long NEW_PART_GRACE_TICKS = 200;

    public enum Result { STORED, ALREADY_STORED, PLAYER_LIMIT, WORLD_LIMIT, READ_ONLY }

    public record Stored(Result result, String id) {
    }

    private record Part(byte[] pixels, UUID uploader, CompoundTag raw, Set<UUID> wearers) {
    }

    private final int perPlayer;
    private final int perWorld;
    private final Map<String, Part> parts = new LinkedHashMap<>();
    /** Entries whose pixels do not match their name, or that could not be read: kept, never served. */
    private final Map<String, Tag> unreadable = new LinkedHashMap<>();
    private CompoundTag extras = new CompoundTag();
    private CompoundTag newerFormat;

    public NpcPartStore() {
        this(PER_PLAYER, PER_WORLD);
    }

    NpcPartStore(int perPlayer, int perWorld) {
        this.perPlayer = perPlayer;
        this.perWorld = perWorld;
    }

    /** Stores a part uploaded by a player; the name comes from the pixels, never from the uploader. */
    public Stored put(byte[] rgba, UUID uploader, long gameTime) {
        byte[] pixels = PartPixels.canonical(rgba);
        String id = PartPixels.idOf(pixels);
        if (newerFormat != null) {
            return new Stored(Result.READ_ONLY, id);
        }
        if (parts.containsKey(id)) {
            return new Stored(Result.ALREADY_STORED, id);
        }
        if (parts.values().stream().filter(part -> uploader.equals(part.uploader())).count() >= perPlayer
                && !freeOne(part -> uploader.equals(part.uploader()), gameTime)) {
            return new Stored(Result.PLAYER_LIMIT, id);
        }
        if (parts.size() + unreadable.size() >= perWorld && !freeOne(part -> true, gameTime)) {
            return new Stored(Result.WORLD_LIMIT, id);
        }
        CompoundTag raw = new CompoundTag();
        raw.putLong("Created", gameTime);
        parts.put(id, new Part(pixels, uploader, raw, new HashSet<>()));
        return new Stored(Result.STORED, id);
    }

    /**
     * Removes the oldest part nobody wears among those chosen, leaving any just uploaded; false if
     * there is none to remove.
     */
    private boolean freeOne(Predicate<Part> among, long gameTime) {
        for (var entry : parts.entrySet()) {
            Part part = entry.getValue();
            boolean justUploaded = gameTime - part.raw().getLong("Created") < NEW_PART_GRACE_TICKS;
            if (among.test(part) && part.wearers().isEmpty() && !justUploaded) {
                parts.remove(entry.getKey());
                return true;
            }
        }
        return false;
    }

    /**
     * This NPC now wears exactly these parts (its look was saved, or it was loaded); parts not stored
     * are ignored. True if that changed anything, so the world's parts need writing again.
     */
    public boolean wear(UUID npc, Collection<String> worn) {
        if (newerFormat != null) {
            return false;
        }
        boolean changed = false;
        for (var entry : parts.entrySet()) {
            changed |= worn.contains(entry.getKey())
                    ? entry.getValue().wearers().add(npc)
                    : entry.getValue().wearers().remove(npc);
        }
        return changed;
    }

    /** The NPC is gone for good (killed or removed): it wears nothing any more. True if that changed anything. */
    public boolean unwear(UUID npc) {
        return wear(npc, List.of());
    }

    /** For operators: removes every part no NPC wears; returns how many. */
    public int removeUnworn() {
        if (newerFormat != null) {
            return 0;
        }
        int before = parts.size();
        parts.values().removeIf(part -> part.wearers().isEmpty());
        return before - parts.size();
    }

    public boolean has(String id) {
        return parts.containsKey(id);
    }

    public Optional<byte[]> get(String id) {
        Part part = parts.get(id);
        return part == null ? Optional.empty() : Optional.of(part.pixels().clone());
    }

    public int size() {
        return parts.size();
    }

    /** Copies another store's parts into this one, keeping this one's limits (for tests). */
    NpcPartStore withAll(NpcPartStore other) {
        parts.putAll(other.parts);
        return this;
    }

    public CompoundTag save() {
        if (newerFormat != null) {
            return newerFormat.copy();
        }
        CompoundTag tag = extras.copy();
        tag.putInt("Version", FORMAT_VERSION);
        CompoundTag saved = new CompoundTag();
        unreadable.forEach((id, entry) -> saved.put(id, entry.copy()));
        parts.forEach((id, part) -> {
            CompoundTag entry = part.raw().copy();
            entry.putByteArray("Pixels", part.pixels());
            if (part.uploader() != null) {
                entry.putUUID("Uploader", part.uploader());
            }
            if (!part.wearers().isEmpty()) {
                ListTag wearers = new ListTag();
                part.wearers().forEach(npc -> wearers.add(NbtUtils.createUUID(npc)));
                entry.put("Wearers", wearers);
            }
            saved.put(id, entry);
        });
        tag.put("Parts", saved);
        return tag;
    }

    public static NpcPartStore load(CompoundTag tag) {
        NpcPartStore store = new NpcPartStore();
        if (tag.isEmpty()) {
            return store;
        }
        if (tag.getInt("Version") != FORMAT_VERSION) {
            store.newerFormat = tag.copy();
        }
        CompoundTag saved = tag.getCompound("Parts");
        for (String id : saved.getAllKeys()) {
            Tag entry = saved.get(id);
            if (!(entry instanceof CompoundTag part) || !part.contains("Pixels", Tag.TAG_BYTE_ARRAY)
                    || !matches(id, part.getByteArray("Pixels"))) {
                store.unreadable.put(id, entry.copy());
                continue;
            }
            UUID uploader = part.hasUUID("Uploader") ? part.getUUID("Uploader") : null;
            Set<UUID> wearers = new HashSet<>();
            for (Tag wearer : part.getList("Wearers", Tag.TAG_INT_ARRAY)) {
                try {
                    wearers.add(NbtUtils.loadUUID(wearer));
                } catch (IllegalArgumentException unreadable) {
                    // A damaged entry only means the part is kept a little longer than needed.
                }
            }
            CompoundTag raw = part.copy();
            raw.remove("Pixels");
            raw.remove("Uploader");
            raw.remove("Wearers");
            store.parts.put(id, new Part(part.getByteArray("Pixels"), uploader, raw, wearers));
        }
        store.extras = tag.copy();
        store.extras.remove("Version");
        store.extras.remove("Parts");
        return store;
    }

    private static boolean matches(String id, byte[] pixels) {
        try {
            return PartPixels.isDrawnId(id) && id.equals(PartPixels.idOf(pixels))
                    && Arrays.equals(pixels, PartPixels.canonical(pixels));
        } catch (IllegalArgumentException wrongSize) {
            return false;
        }
    }
}
