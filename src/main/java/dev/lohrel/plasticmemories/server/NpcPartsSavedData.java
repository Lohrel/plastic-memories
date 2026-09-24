package dev.lohrel.plasticmemories.server;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Keeps the world's drawn parts (ADR 018) with the world, in the overworld so every dimension shares
 * one copy. The format and its rules are NpcPartStore's.
 */
public final class NpcPartsSavedData extends SavedData {
    private static final String DATA_NAME = "plastic_memories_npc_parts";
    private static final Factory<NpcPartsSavedData> FACTORY = new Factory<>(
            NpcPartsSavedData::new,
            NpcPartsSavedData::load,
            // No vanilla data fixer: those are written for vanilla structures, not ours.
            null);

    private NpcPartStore store = new NpcPartStore();

    public static NpcPartsSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    public NpcPartStore store() {
        return store;
    }

    /** Call after a change to the store, so it is written with the world. */
    public void changed() {
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag saved = store.save();
        saved.getAllKeys().forEach(key -> tag.put(key, saved.get(key)));
        return tag;
    }

    private static NpcPartsSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        NpcPartsSavedData data = new NpcPartsSavedData();
        data.store = NpcPartStore.load(tag);
        return data;
    }
}
