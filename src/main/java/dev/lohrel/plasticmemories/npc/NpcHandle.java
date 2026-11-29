package dev.lohrel.plasticmemories.npc;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;

/** What the mod's tasks and decisions need from an NPC, kept apart from the entity class itself. */
public interface NpcHandle {
    UUID id();

    Mob entity();

    Container inventory();

    /** What she holds for whom (ADR 027 §2), kept on the entity. */
    default HeldFor heldFor() {
        return entity().getData(NpcAttachments.HELD_FOR);
    }

    /** Whether this player is liked enough to ask for a skill. */
    boolean canAssignSkill(ServerPlayer player);

    /** False while the NPC is busy with its own work. */
    boolean availableForSkill();

    /** How this NPC is doing, from this player's point of view, in our own terms. */
    NpcState stateFor(ServerPlayer player);

    /** Where this NPC lives, in its current dimension, if it has a home at all. */
    default Optional<BlockPos> home() {
        return Optional.empty();
    }

    /** Plays an animation, for NPCs that have them; others ignore it. */
    default void gesture(NpcGesture gesture) {
    }

    /** Ends a held animation, such as a hug. */
    default void endGesture() {
    }

    /** Shows an expression on the NPC's face for a while (ADR 019), for NPCs that have one. */
    default void express(NpcExpression expression, int ticks) {
    }

    /**
     * Takes in hand the first thing the NPC carries that a task needs (ADR 027 §1): the axe it chops
     * with, the food it brings. Only what it has: there are no copies for show. An NPC without a
     * player's hands works with it where it is, in its inventory, without showing it.
     *
     * @return the stack itself, so wear and use land on it; empty when the NPC has none of it
     */
    default ItemStack hold(Predicate<ItemStack> what) {
        Container pack = inventory();
        for (int slot = 0; slot < pack.getContainerSize(); slot++) {
            ItemStack stack = pack.getItem(slot);
            if (!stack.isEmpty() && what.test(stack)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * Eats one of something, already out of whoever's hands it was in, as a player eats: into the food bar,
     * with what the food does. False for an NPC without a food bar: it is just gone.
     */
    default boolean eatNow(ItemStack one) {
        return false;
    }

    /** Whether experience is hers to earn (ADR 027 §1); an NPC without it leaves the orbs for players. */
    default boolean earnsExperience() {
        return false;
    }

    default void giveExperience(int points) {
    }

    /** Work done for her by her hands tires her, as a player's tires them (ADR 027 §1). */
    default void tire(float exhaustion) {
    }

    /** Nothing in her main hand, for work done by hand: an empty hotbar slot, when the NPC has hands and one. */
    default void emptyHand() {
    }

    /** In the bath or out of it (ADR 017: the towel instead of the clothes). */
    default void setBathing(boolean inTheBath) {
    }
}
