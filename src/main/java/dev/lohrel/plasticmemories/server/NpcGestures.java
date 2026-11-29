package dev.lohrel.plasticmemories.server;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;

/**
 * The arm movements an NPC can make without anyone writing an animation. A swing is the one pose
 * the game replicates by itself, so everyone nearby sees it and no packet of ours is involved.
 *
 * <p>Poses the game does not animate, such as a hug, are our own animations ({@code NpcHandle.gesture}).
 */
final class NpcGestures {
    /** A second between reaches: often enough to look busy, rare enough not to look frantic. */
    private static final int WORK_INTERVAL_TICKS = 20;
    /** Two and a half seconds: an arm lifted out of the water now and then, nobody in a hurry. */
    private static final int WASHING_INTERVAL_TICKS = 50;

    private NpcGestures() {
    }

    /** Hands into the fire, or into the chest: one arm, then the other, while the NPC works. */
    static void working(Mob npc, long gameTime) {
        alternate(npc, gameTime, WORK_INTERVAL_TICKS);
    }

    /** Washing: the same reach as working, slowly. */
    static void washing(Mob npc, long gameTime) {
        alternate(npc, gameTime, WASHING_INTERVAL_TICKS);
    }

    private static void alternate(Mob npc, long gameTime, int interval) {
        if (gameTime % interval != 0) {
            return;
        }
        npc.swing(gameTime % (interval * 2L) == 0
                ? InteractionHand.MAIN_HAND
                : InteractionHand.OFF_HAND);
    }
}
