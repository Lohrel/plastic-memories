package dev.lohrel.plasticmemories.server;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;

/**
 * The arm movements an NPC can make without anyone writing an animation. A swing is the one pose
 * the game replicates by itself, so everyone nearby sees it and no packet of ours is involved.
 *
 * <p>Poses that the game does not animate, such as holding both arms out, would mean reaching into
 * the villager's model at render time. That is a different mod's code, so it is not done here.
 */
final class NpcGestures {
    /** A second between reaches: often enough to look busy, rare enough not to look frantic. */
    private static final int WORK_INTERVAL_TICKS = 20;

    private NpcGestures() {
    }

    /** Hands into the fire, or into the chest: one arm, then the other, while the NPC works. */
    static void working(Mob npc, long gameTime) {
        if (gameTime % WORK_INTERVAL_TICKS != 0) {
            return;
        }
        npc.swing(gameTime % (WORK_INTERVAL_TICKS * 2) == 0
                ? InteractionHand.MAIN_HAND
                : InteractionHand.OFF_HAND);
    }
}
