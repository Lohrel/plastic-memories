package dev.lohrel.plasticmemories.entity;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;

/**
 * Our NPC's own saved fields, versioned from the first release (AGENTS.md). Everything this build
 * does not know about is kept and written back, so saving with an older build never strips what a
 * newer one added. The inventory is carried as its list of item tags; the entity reads the items,
 * which needs the world's registries.
 */
public final class NpcSaveData {
    /** Version 1: relationships, home and its dimension, inventory. Bump with a migration and a new fixture. */
    public static final int VERSION = 1;

    private CompoundTag everything = new CompoundTag();
    private NpcRelationships relationships = new NpcRelationships();
    private Optional<BlockPos> home = Optional.empty();
    private Optional<String> homeDimension = Optional.empty();
    private ListTag inventory = new ListTag();

    public static NpcSaveData load(CompoundTag tag) {
        NpcSaveData data = new NpcSaveData();
        data.everything = tag.copy();
        data.relationships = NpcRelationships.load(tag.getCompound("Relationships"));
        data.home = NbtUtils.readBlockPos(tag, "Home");
        data.homeDimension = tag.contains("HomeDimension", Tag.TAG_STRING)
                ? Optional.of(tag.getString("HomeDimension")) : Optional.empty();
        data.inventory = tag.getList("Inventory", Tag.TAG_COMPOUND);
        return data;
    }

    public CompoundTag save() {
        CompoundTag tag = everything.copy();
        tag.putInt("version", VERSION);
        tag.put("Relationships", relationships.save());
        tag.remove("Home");
        tag.remove("HomeDimension");
        home.ifPresent(pos -> tag.put("Home", NbtUtils.writeBlockPos(pos)));
        homeDimension.ifPresent(dimension -> tag.putString("HomeDimension", dimension));
        tag.put("Inventory", inventory.copy());
        return tag;
    }

    public NpcRelationships relationships() {
        return relationships;
    }

    public Optional<BlockPos> home() {
        return home;
    }

    public Optional<String> homeDimension() {
        return homeDimension;
    }

    public ListTag inventory() {
        return inventory;
    }

    void setHome(BlockPos pos, String dimension) {
        home = Optional.of(pos.immutable());
        homeDimension = Optional.of(dimension);
    }

    void setInventory(ListTag items) {
        inventory = items;
    }
}
