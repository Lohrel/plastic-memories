package dev.lohrel.plasticmemories.entity;

import dev.lohrel.plasticmemories.npc.NpcAppearance;
import java.util.Optional;
import java.util.UUID;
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
    /**
     * Version 1: relationships, home and its dimension, inventory; later without a bump, as optional
     * fields: appearance, owner, the home she is assigned to (ADR 021), the hotbar slot she holds, her
     * food bar and her experience (ADR 027). Bump with a migration and a new fixture.
     */
    public static final int VERSION = 1;

    private CompoundTag everything = new CompoundTag();
    private NpcRelationships relationships = new NpcRelationships();
    private Optional<BlockPos> home = Optional.empty();
    private Optional<String> homeDimension = Optional.empty();
    private ListTag inventory = new ListTag();
    /** The hotbar slot in her main hand, 0 to 8 (ADR 027 §1). */
    private int selectedSlot;
    /** Her food bar (ADR 027 §1), as NpcFood saves it; empty before she had one. */
    private CompoundTag food = new CompoundTag();
    /** Her experience points (ADR 027 §1). */
    private int experience;
    private NpcAppearance appearance = NpcAppearance.DEFAULT;
    /** The look as it was saved, with anything this build cannot read, such as a newer build's parts. */
    private CompoundTag appearanceTag = new CompoundTag();
    private boolean appearanceChanged;
    private Optional<UUID> owner = Optional.empty();
    /** The marked home she belongs to (ADR 021), apart from "home", the spot she strolls around. */
    private Optional<UUID> homeId = Optional.empty();

    public static NpcSaveData load(CompoundTag tag) {
        NpcSaveData data = new NpcSaveData();
        data.everything = tag.copy();
        data.relationships = NpcRelationships.load(tag.getCompound("Relationships"));
        data.home = NbtUtils.readBlockPos(tag, "Home");
        data.homeDimension = tag.contains("HomeDimension", Tag.TAG_STRING)
                ? Optional.of(tag.getString("HomeDimension")) : Optional.empty();
        data.inventory = tag.getList("Inventory", Tag.TAG_COMPOUND);
        data.selectedSlot = Math.clamp(tag.getInt("SelectedSlot"), 0, PlasticNpc.HOTBAR - 1);
        data.food = tag.getCompound("Food");
        data.experience = Math.max(0, tag.getInt("Experience"));
        data.appearanceTag = tag.getCompound("Appearance");
        data.appearance = NpcAppearance.load(data.appearanceTag);
        data.owner = tag.hasUUID("Owner") ? Optional.of(tag.getUUID("Owner")) : Optional.empty();
        data.homeId = tag.hasUUID("HomeId") ? Optional.of(tag.getUUID("HomeId")) : Optional.empty();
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
        tag.putInt("SelectedSlot", selectedSlot);
        tag.put("Food", food.copy());
        tag.putInt("Experience", experience);
        tag.remove("Appearance");
        CompoundTag look = appearanceToSave();
        if (!look.isEmpty()) {
            tag.put("Appearance", look);
        }
        tag.remove("Owner");
        owner.ifPresent(player -> tag.putUUID("Owner", player));
        tag.remove("HomeId");
        homeId.ifPresent(home -> tag.putUUID("HomeId", home));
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

    public int selectedSlot() {
        return selectedSlot;
    }

    void setSelectedSlot(int slot) {
        selectedSlot = Math.clamp(slot, 0, PlasticNpc.HOTBAR - 1);
    }

    public CompoundTag food() {
        return food;
    }

    void setFood(CompoundTag saved) {
        food = saved;
    }

    public int experience() {
        return experience;
    }

    void setExperience(int points) {
        experience = Math.max(0, points);
    }

    public NpcAppearance appearance() {
        return appearance;
    }

    /**
     * Whether the look was saved by a newer build in a format this one cannot read: a field may mean
     * something else there, so it is shown as read but never changed here.
     */
    public boolean appearanceReadOnly() {
        return appearanceTag.getInt("version") > NpcAppearance.VERSION;
    }

    /** False, changing nothing, when the look is read-only (see appearanceReadOnly). */
    boolean setAppearance(NpcAppearance look) {
        if (appearanceReadOnly()) {
            return false;
        }
        appearance = look;
        appearanceChanged = true;
        return true;
    }

    /**
     * An untouched look is written back exactly as it was read, so a newer build's parts and fields
     * survive a save by this one. A changed look (only possible in this build's format) is written
     * over it, keeping the fields this build does not know.
     */
    private CompoundTag appearanceToSave() {
        if (!appearanceChanged) {
            return appearanceTag.copy();
        }
        CompoundTag merged = appearanceTag.copy();
        merged.merge(appearance.save());
        merged.putInt("version", NpcAppearance.VERSION);
        return merged;
    }

    public Optional<UUID> owner() {
        return owner;
    }

    void setOwner(UUID player) {
        owner = Optional.of(player);
    }

    public Optional<UUID> homeId() {
        return homeId;
    }

    void setHomeId(UUID home) {
        homeId = Optional.of(home);
    }

    void clearHomeId() {
        homeId = Optional.empty();
    }
}
