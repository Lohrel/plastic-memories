package dev.lohrel.plasticmemories.home;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.slf4j.Logger;

/**
 * Saves the homes of a world (ADR 021). Always stored in the overworld, one copy for every dimension;
 * each home names its own.
 *
 * <p>Compatibility rules, as for NPC profiles:
 * <ul>
 *   <li>Older saves are upgraded by {@link #migrate}; the v1 fixture test keeps them loading forever.</li>
 *   <li>Unknown fields, and areas this build does not know, are carried through load and save.</li>
 *   <li>Renaming, removing or changing the meaning of a field needs a version bump and a migration.</li>
 *   <li>A save from a newer, unknown version is kept byte-for-byte and made read-only.</li>
 *   <li>Entries that fail validation are written back unchanged.</li>
 * </ul>
 */
public final class HomesSavedData extends SavedData {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final int FORMAT_VERSION = 1;
    private static final String DATA_NAME = "plastic_memories_homes";
    private static final Factory<HomesSavedData> FACTORY = new Factory<>(HomesSavedData::new, HomesSavedData::load, null);

    private final Map<UUID, Home> homes = new LinkedHashMap<>();
    private final Map<String, Tag> unreadableEntries = new LinkedHashMap<>();
    private final Map<UUID, CompoundTag> rawEntries = new LinkedHashMap<>();
    private CompoundTag unrecognizedFormat;

    public static HomesSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    public Optional<Home> home(UUID id) {
        return Optional.ofNullable(homes.get(id));
    }

    public List<Home> ownedBy(UUID player) {
        return homes.values().stream().filter(home -> home.owner().equals(player)).toList();
    }

    public List<Home> all() {
        return List.copyOf(homes.values());
    }

    /** Returns false (and changes nothing) when the data is read-only because of an unknown format version. */
    public boolean put(Home home) {
        if (unrecognizedFormat != null) {
            return false;
        }
        homes.put(home.id(), home);
        unreadableEntries.remove(home.id().toString());
        setDirty();
        return true;
    }

    public boolean remove(UUID id) {
        if (unrecognizedFormat != null || homes.remove(id) == null) {
            return false;
        }
        rawEntries.remove(id);
        setDirty();
        return true;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (unrecognizedFormat != null) {
            return unrecognizedFormat.copy();
        }
        tag.putInt("Version", FORMAT_VERSION);
        CompoundTag saved = new CompoundTag();
        unreadableEntries.forEach((key, entry) -> saved.put(key, entry.copy()));
        homes.forEach((id, home) -> saved.put(id.toString(), write(home, rawEntries.get(id))));
        tag.put("Homes", saved);
        return tag;
    }

    private static CompoundTag write(Home home, CompoundTag raw) {
        CompoundTag entry = raw == null ? new CompoundTag() : raw.copy();
        entry.putString("Owner", home.owner().toString());
        ListTag members = new ListTag();
        home.members().stream().map(UUID::toString).sorted().forEach(member -> members.add(StringTag.valueOf(member)));
        entry.put("Members", members);
        entry.putString("Dimension", home.dimension());
        entry.put("Bounds", writeBox(home.bounds()));
        // Areas this build does not know stay as they were; the known ones are written from the home.
        CompoundTag areas = entry.contains("Areas", Tag.TAG_COMPOUND) ? entry.getCompound("Areas") : new CompoundTag();
        for (HomeArea area : HomeArea.values()) {
            areas.remove(area.name());
            if (!home.boxes(area).isEmpty()) {
                ListTag boxes = new ListTag();
                home.boxes(area).forEach(box -> boxes.add(writeBox(box)));
                areas.put(area.name(), boxes);
            }
        }
        entry.put("Areas", areas);
        // Optional (ADR 034 §3): an older build carries it through as a field it does not know.
        home.shower().ifPresentOrElse(
                spot -> entry.put("Shower", new IntArrayTag(new int[] {spot.getX(), spot.getY(), spot.getZ()})),
                () -> entry.remove("Shower"));
        return entry;
    }

    private static CompoundTag writeBox(HomeBox box) {
        CompoundTag tag = new CompoundTag();
        tag.put("Min", new IntArrayTag(new int[] {box.min().getX(), box.min().getY(), box.min().getZ()}));
        tag.put("Max", new IntArrayTag(new int[] {box.max().getX(), box.max().getY(), box.max().getZ()}));
        return tag;
    }

    public static HomesSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        HomesSavedData data = new HomesSavedData();
        if (tag.isEmpty()) {
            return data;
        }
        int version = tag.getInt("Version");
        if (version >= 1 && version < FORMAT_VERSION) {
            try {
                tag = migrate(tag, version);
                version = FORMAT_VERSION;
            } catch (RuntimeException exception) {
                LOGGER.error("Plastic Memories: could not upgrade home data from format version {}.", version, exception);
            }
        }
        if (version != FORMAT_VERSION) {
            LOGGER.warn("Plastic Memories: home data has format version {}, this build supports {}."
                    + " Homes are read-only until the mod is updated.", version, FORMAT_VERSION);
            data.unrecognizedFormat = tag.copy();
            return data;
        }
        CompoundTag saved = tag.getCompound("Homes");
        for (String key : saved.getAllKeys()) {
            if (saved.getTagType(key) != Tag.TAG_COMPOUND) {
                data.unreadableEntries.put(key, saved.get(key).copy());
                continue;
            }
            CompoundTag entry = saved.getCompound(key);
            try {
                UUID id = UUID.fromString(key);
                data.homes.put(id, read(id, entry));
                data.rawEntries.put(id, entry.copy());
            } catch (IllegalArgumentException | NullPointerException exception) {
                // Bad UUID, a box past the limits, overlapping areas: kept as it is rather than lost.
                data.unreadableEntries.put(key, entry.copy());
            }
        }
        return data;
    }

    private static Home read(UUID id, CompoundTag entry) {
        Set<UUID> members = new HashSet<>();
        entry.getList("Members", Tag.TAG_STRING).forEach(member -> members.add(UUID.fromString(member.getAsString())));
        Map<HomeArea, List<HomeBox>> areas = new EnumMap<>(HomeArea.class);
        CompoundTag savedAreas = entry.getCompound("Areas");
        for (HomeArea area : HomeArea.values()) {
            List<HomeBox> boxes = new ArrayList<>();
            savedAreas.getList(area.name(), Tag.TAG_COMPOUND).forEach(box -> boxes.add(readBox((CompoundTag) box)));
            areas.put(area, boxes);
        }
        if (!entry.contains("Owner", Tag.TAG_STRING) || !entry.contains("Dimension", Tag.TAG_STRING)) {
            throw new IllegalArgumentException("A home needs an owner and a dimension.");
        }
        int[] shower = entry.getIntArray("Shower");
        return new Home(id, UUID.fromString(entry.getString("Owner")), members, entry.getString("Dimension"),
                readBox(entry.getCompound("Bounds")), areas,
                shower.length == 3 ? Optional.of(new BlockPos(shower[0], shower[1], shower[2])) : Optional.empty());
    }

    private static HomeBox readBox(CompoundTag tag) {
        int[] min = tag.getIntArray("Min");
        int[] max = tag.getIntArray("Max");
        if (min.length != 3 || max.length != 3) {
            throw new IllegalArgumentException("A box needs two corners of three coordinates.");
        }
        return HomeBox.of(new BlockPos(min[0], min[1], min[2]), new BlockPos(max[0], max[1], max[2]));
    }

    /**
     * Upgrades a save one version at a time up to FORMAT_VERSION. When bumping FORMAT_VERSION, add a
     * case for the old version and a fixture test for it; never edit an existing case.
     */
    static CompoundTag migrate(CompoundTag tag, int fromVersion) {
        CompoundTag upgraded = tag.copy();
        for (int version = fromVersion; version < FORMAT_VERSION; version++) {
            switch (version) {
                default -> throw new IllegalStateException("No migration from format version " + version);
            }
        }
        return upgraded;
    }
}
