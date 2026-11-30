package dev.lohrel.plasticmemories.server;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;

/**
 * Something invisible for an NPC to sit on. Sitting is riding: the game already poses a passenger
 * sitting, so the NPC sits on an armour stand nobody can see rather than this mod inventing a pose
 * for someone else's model.
 *
 * <p>A rider is also carried, not walking, so the villager's own urges to wander or to swim to the
 * surface have nothing to act on while seated.
 *
 * <p>A seat must never outlive its task. A chunk that unloads saves the NPC still seated before any
 * task hears about it, and so does a crash; loaded again, they would sit there for good on
 * something nobody can see or break. Every seat is therefore tagged, and any tagged seat that turns
 * up without a task holding it is taken away and the NPC set on their feet.
 */
final class NpcSeat {
    static final String TAG = "plastic_memories_seat";

    /** The seats a running task is holding. Anything else carrying the tag is litter. */
    private static final Set<UUID> HELD = new HashSet<>();
    /** Found while the level was adding entities, which is no time to remove one. */
    private static final List<Entity> ABANDONED = new ArrayList<>();

    private final Mob npc;
    private ArmorStand stand;

    NpcSeat(Mob npc) {
        this.npc = npc;
    }

    /**
     * Sits the NPC down with their feet at this height.
     *
     * @return false if the game would not let them sit, in which case nothing is left behind
     */
    boolean sit(ServerLevel level, double x, double feetY, double z) {
        if (stand != null) {
            return true;
        }
        ArmorStand stool = new ArmorStand(EntityType.ARMOR_STAND, level);
        // A marker has no hitbox: nobody can click it, hang armour on it, or find it under their
        // crosshair. The setter is private, so it goes the way /summon would set it.
        CompoundTag data = stool.saveWithoutId(new CompoundTag());
        data.putBoolean("Marker", true);
        data.putBoolean("Invisible", true);
        data.putBoolean("NoGravity", true);
        data.putBoolean("Invulnerable", true);
        data.putBoolean("Silent", true);
        data.putBoolean("NoBasePlate", true);
        stool.load(data);
        stool.addTag(TAG);
        // A passenger rides at its vehicle's attachment point. The seat goes down by exactly that
        // offset, read from the stand itself so it stays right whatever shape the game gives it.
        double lift = stool.getDimensions(stool.getPose()).attachments().get(EntityAttachment.PASSENGER, 0, 0.0f).y;
        stool.setPos(x, feetY - lift, z);
        // Held before it joins the level, or the sweep below would take it for litter.
        HELD.add(stool.getUUID());
        if (!level.addFreshEntity(stool)) {
            HELD.remove(stool.getUUID());
            return false;
        }
        if (npc.startRiding(stool, true)) {
            stand = stool;
            return true;
        }
        HELD.remove(stool.getUUID());
        stool.discard();
        return false;
    }

    /**
     * Whatever else happens, the seat goes away with the NPC off it. An invisible entity left behind
     * in someone's world is the kind of litter nobody can find to remove.
     */
    void stand() {
        if (stand == null) {
            return;
        }
        npc.stopRiding();
        // Up again: her body turns freely.
        if (npc instanceof dev.lohrel.plasticmemories.entity.PlasticNpc ours) {
            ours.seatFacing(Float.NaN);
        }
        HELD.remove(stand.getUUID());
        stand.discard();
        stand = null;
    }

    /** Called for every entity joining a server level. */
    static void joined(Entity entity) {
        if (entity instanceof ArmorStand && entity.getTags().contains(TAG) && !HELD.contains(entity.getUUID())) {
            ABANDONED.add(entity);
        }
    }

    /** Takes away abandoned seats. Called once a tick, outside the level's own entity loading. */
    static void sweep() {
        if (ABANDONED.isEmpty()) {
            return;
        }
        for (Entity seat : ABANDONED) {
            if (!seat.isRemoved()) {
                seat.ejectPassengers();
                seat.discard();
            }
        }
        ABANDONED.clear();
    }

    static void clear() {
        HELD.clear();
        ABANDONED.clear();
    }
}
