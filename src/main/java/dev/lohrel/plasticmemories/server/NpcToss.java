package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.npc.HeldFor;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Handing things over as a player does (ADR 027 §1): tossed from her eyes to the player's feet, as the
 * game throws a player's dropped item, with a player's pickup delay. Meant for that player: no other
 * player picks it up, nor she (mobs and hoppers heed no one, as with any tossed item). Only what their
 * pockets have room for, as a considerate player hands things over: the rest she keeps, rather than
 * leave it to lie and vanish.
 */
final class NpcToss {
    /** A tossed item waits two seconds before it may be picked up, as a player's does. */
    static final int PICKUP_DELAY = 40;

    /**
     * @param count how many she tossed
     * @param full  whether some she could have handed over did not fit in their pockets
     */
    record Tossed(int count, boolean full) {
    }

    private NpcToss() {
    }

    /**
     * Tosses at the player's feet, up to {@code maximum}, what is wanted and she may hand them (`HeldFor`),
     * never what she holds for someone else, and no more than their pockets have room for. Tells
     * {@code given} each stack once it is out in the world.
     */
    static Tossed allowed(NpcHandle npc, ServerPlayer to, int maximum, Predicate<ItemStack> wanted,
                          HeldFor.Allowance allowance, Consumer<ItemStack> given) {
        Container pack = npc.inventory();
        Mob body = npc.entity();
        Container room = pocketsOf(to);
        int tossed = 0;
        boolean full = false;
        for (int slot = 0; slot < pack.getContainerSize() && tossed < maximum; slot++) {
            ItemStack stack = pack.getItem(slot);
            int spare = stack.isEmpty() || !wanted.test(stack) ? 0 : Math.min(stack.getCount(), allowance.left(stack));
            int count = Math.min(spare, maximum - tossed);
            if (count <= 0) {
                continue;
            }
            int fits = FoodTransfer.insertInto(room, stack.copyWithCount(count));
            if (fits < count) {
                full = true;
            }
            if (fits <= 0) {
                continue;
            }
            ItemStack thrown = stack.split(fits);
            if (!toss(body, to, thrown)) {
                // The world would not have it (another mod refused the item): it stays hers.
                stack.grow(fits);
                continue;
            }
            pack.setChanged();
            allowance.use(thrown, fits);
            given.accept(thrown.copy());
            tossed += fits;
        }
        if (tossed > 0) {
            body.getLookControl().setLookAt(to);
            body.swing(InteractionHand.MAIN_HAND);
        }
        return new Tossed(tossed, full);
    }

    /** A copy of the player's pockets (hotbar and main inventory), to see what would fit. */
    private static Container pocketsOf(ServerPlayer player) {
        SimpleContainer copy = new SimpleContainer(Inventory.INVENTORY_SIZE);
        for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
            copy.setItem(slot, player.getInventory().getItem(slot).copy());
        }
        return copy;
    }

    /** As Player.drop: from just below the eyes, forward and a little up, with a little scatter. */
    private static boolean toss(Mob body, ServerPlayer to, ItemStack stack) {
        ServerLevel level = (ServerLevel) body.level();
        ItemEntity item = new ItemEntity(level, body.getX(), body.getEyeY() - 0.3, body.getZ(), stack);
        item.setPickUpDelay(PICKUP_DELAY);
        item.setThrower(body);
        item.setTarget(to.getUUID());
        Vec3 towards = new Vec3(to.getX() - body.getX(), 0.0, to.getZ() - body.getZ());
        Vec3 forward = towards.lengthSqr() < 1.0E-4 ? Vec3.ZERO : towards.normalize();
        RandomSource random = body.getRandom();
        float angle = random.nextFloat() * Mth.TWO_PI;
        float scatter = 0.02f * random.nextFloat();
        item.setDeltaMovement(forward.x * 0.3 + Mth.cos(angle) * scatter,
                0.1 + (random.nextFloat() - random.nextFloat()) * 0.1,
                forward.z * 0.3 + Mth.sin(angle) * scatter);
        return level.addFreshEntity(item);
    }
}
