package dev.lohrel.plasticmemories.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;

/** The walk back to whoever asked, shared by every task that brings something (cook, food, wood, fish). */
final class WalkToAsker {
    /** Close enough to toss it to their feet, as a player hands things over. */
    static final double REACH_SQUARED = 2.5 * 2.5;
    /** Five seconds on a path that stops short of them without getting a block closer: no way there. */
    static final int NO_CLOSER_TICKS = 100;
    /** Thirty seconds of standing and waiting, in all, before she says so and keeps it. */
    static final int WAIT_TICKS = 20 * 30;
    /** While she waits, how often she checks whether a way has opened: steps built, a door opened. */
    private static final int PROBE_TICKS = 40;

    enum Step {
        WALKING,
        WAITING,
        ARRIVED,
        GAVE_UP
    }

    private final Mob npc;
    private final ServerPlayer player;
    private final NpcNavigator navigator;
    private double closest = Double.MAX_VALUE;
    private long closerAt;
    private boolean waiting;
    private int waited;
    private long probedAt;

    WalkToAsker(Mob npc, ServerPlayer player, NpcNavigator navigator) {
        this.npc = npc;
        this.player = player;
        this.navigator = navigator;
    }

    Step tick(long gameTime) {
        // In sight too: a toss through glass lands where they can't pick it up. A player crouching behind a
        // fence can fail this for a moment; it is checked again every tick while she waits.
        if (npc.distanceToSqr(player) <= REACH_SQUARED && npc.hasLineOfSight(player)) {
            return Step.ARRIVED;
        }
        if (waiting) {
            if (++waited > WAIT_TICKS) {
                return Step.GAVE_UP;
            }
            boolean probe = gameTime - probedAt >= PROBE_TICKS;
            if (probe) {
                probedAt = gameTime;
            }
            if (!probe || !navigator.canReachNow(player)) {
                navigator.waitAt(player, gameTime);
                return Step.WAITING;
            }
            waiting = false;
            closest = Double.MAX_VALUE;
            navigator.resetProgress(gameTime);
        }
        navigator.walkTo(player, gameTime);
        double distance = Math.sqrt(npc.distanceToSqr(player));
        // Only a path that stops short starts the clock: a whole one may lead away first, round a wall.
        if (!navigator.partialPath() || distance < closest - 1.0) {
            closest = distance;
            closerAt = gameTime;
        }
        if (navigator.cannotReach() || navigator.stuck(gameTime) || gameTime - closerAt > NO_CLOSER_TICKS) {
            navigator.stop();
            waiting = true;
            probedAt = gameTime;
            navigator.waitAt(player, gameTime);
            return Step.WAITING;
        }
        return Step.WALKING;
    }
}
