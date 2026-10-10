package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.npc.NpcHandle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

/**
 * Picking up what her work dropped, as a player picks things up (ADR 027 §1): what lies within a
 * player's pickup reach of her once it may be picked up, into her pack. Only what her own work shook
 * loose: the player's things, tossed or lost, are not hers to take.
 */
final class DropPickup {
    private final List<ItemEntity> drops = new ArrayList<>();
    private final UUID asker;

    /** @param asker who she works for: what was dropped for them (a mod's target) she may pick up too */
    DropPickup(UUID asker) {
        this.asker = asker;
    }

    void add(ItemEntity drop) {
        drops.add(drop);
    }

    /** Picks up what is in reach and may be picked up; tells {@code kept} what went into her pack. */
    void pickUp(NpcHandle npc, Consumer<ItemStack> kept) {
        Mob body = npc.entity();
        // A player's own reach for things on the ground (Player.aiStep).
        AABB reach = body.getBoundingBox().inflate(1.0, 0.5, 1.0);
        drops.removeIf(drop -> !drop.isAlive());
        for (ItemEntity drop : drops) {
            // Never added to the world (another mod took it, or cancelled the drop): not there to pick up.
            if (!drop.isAddedToLevel() || !drop.getBoundingBox().intersects(reach) || drop.hasPickUpDelay()
                    || !forHer(drop, body)) {
                continue;
            }
            ItemStack stack = drop.getItem();
            int fitted = FoodTransfer.insertInto(npc.inventory(), stack);
            if (fitted <= 0) {
                continue;
            }
            body.take(drop, fitted);
            kept.accept(stack.copyWithCount(fitted));
            stack.shrink(fitted);
            if (stack.isEmpty()) {
                drop.discard();
            } else {
                // A copy: the same stack would not count as a change, and others would see the old count.
                drop.setItem(stack.copy());
            }
        }
        drops.removeIf(drop -> !drop.isAlive());
    }

    private boolean forHer(ItemEntity drop, Mob body) {
        UUID target = drop.getTarget();
        return target == null || target.equals(asker) || target.equals(body.getUUID());
    }

    /** The nearest of what is still lying there. */
    Optional<ItemEntity> nearest(Mob body) {
        return drops.stream().filter(drop -> drop.isAlive() && drop.isAddedToLevel())
                .min(Comparator.comparingDouble(body::distanceToSqr));
    }

    /** Given up on: out of her way to get to. */
    void forget(ItemEntity drop) {
        drops.remove(drop);
    }

    boolean isEmpty() {
        drops.removeIf(drop -> !drop.isAlive());
        return drops.stream().noneMatch(ItemEntity::isAddedToLevel);
    }
}
