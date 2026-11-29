package dev.lohrel.plasticmemories.server;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * Walking, for skills that need the NPC to go somewhere. Our NPC (ADR 015) has no villager brain:
 * it walks by its navigation directly, and "is it threatened" or "can it not get there" are answered
 * from the world.
 */
final class NpcNavigator {
    /**
     * Two blocks: the same reach a container needs, so arriving and being able to open it are the
     * same moment. Walking onto the target block is impossible when it is a chest or a furnace.
     */
    static final int CLOSE_ENOUGH = 1;
    /** Seven blocks: close enough that it is coming for them, not just somewhere in the village. */
    private static final double DANGER_RANGE = 7.0;
    /** Give up on a target the NPC has not got closer to for five seconds. */
    private static final int NO_PROGRESS_TICKS = 100;

    private final Mob mob;
    private float speed;
    private final MovementProgress progress = new MovementProgress(NO_PROGRESS_TICKS);
    /** Whether the last path asked for could not be found. */
    private boolean pathFailed;
    /** Where the current path leads, and when it was planned. */
    private BlockPos pathTarget;
    private long pathPlannedAt = Long.MIN_VALUE;
    /** Half a second between plans: a full pathfind every tick after a walking player is wasteful. */
    private static final int REPLAN_TICKS = 10;

    NpcNavigator(Mob mob, double speed) {
        this.mob = mob;
        this.speed = (float) speed;
    }

    /** For a walk whose pace changes on the way, like keeping step with someone. */
    void setSpeed(double speed) {
        this.speed = (float) speed;
    }

    void walkTo(BlockPos target, long gameTime) {
        walk(new BlockPosTracker(target), gameTime);
    }

    void walkTo(Entity target, long gameTime) {
        walk(new EntityTracker(target, false), gameTime);
    }

    private void walk(PositionTracker target, long gameTime) {
        planPath(target.currentPosition(), gameTime);
        Vec3 position = mob.position();
        progress.record(position.x, position.y, position.z, gameTime);
    }

    /**
     * The pathfinder refuses to plan while the NPC is mid-jump or stepping down, and would drop the path
     * it has too, so planning waits until it lands (ReachableTargets.plansFromHere); that refusal is not
     * "cannot get there".
     */
    private void planPath(Vec3 position, long gameTime) {
        if (!ReachableTargets.plansFromHere(mob)) {
            return;
        }
        BlockPos block = BlockPos.containing(position);
        boolean sameTarget = block.equals(pathTarget) && !mob.getNavigation().isDone();
        if (sameTarget && gameTime - pathPlannedAt < REPLAN_TICKS) {
            return;
        }
        pathTarget = block;
        pathPlannedAt = gameTime;
        if (mob.level().getBlockState(block).isSolid()) {
            // A log or a chest: planned as given, not lifted to the top of its column (see pathTo).
            Path path = ReachableTargets.pathTo(mob, block, CLOSE_ENOUGH);
            pathFailed = path == null || !mob.getNavigation().moveTo(path, speed);
        } else {
            // Anything else as the game plans it, which also brings a target in mid-air (a jumping
            // player) down to the ground.
            pathFailed = !mob.getNavigation().moveTo(position.x, position.y, position.z, speed);
        }
    }

    /** Keeps the NPC where it is, watching something: standing over a furnace, waiting for dinner. */
    void waitAt(BlockPos focus, long gameTime) {
        hold(new BlockPosTracker(focus), gameTime);
    }

    /** The same, watching a person: their face, not the block they stand on. */
    void waitAt(Entity focus, long gameTime) {
        hold(new EntityTracker(focus, true), gameTime);
    }

    private void hold(PositionTracker focus, long gameTime) {
        // Standing still is not being stuck: the clock for the next walk starts from here.
        resetProgress(gameTime);
        if (threatened()) {
            // Something is on them. Whatever they were asked to stand and do can wait: holding them
            // still here would keep them there while it closed the distance.
            return;
        }
        Vec3 looking = focus.currentPosition();
        mob.getLookControl().setLookAt(looking.x, looking.y, looking.z);
        mob.getNavigation().stop();
    }

    /**
     * The last step, straight at a point, with no path. Pathfinding stops a block short of its goal,
     * which is right for a chest and wrong for a hug, and it will not walk into water it could go
     * round. Collision still applies: the NPC ends up against the player, not inside them.
     *
     * <p>Lasts one tick, so it is called every tick for as long as the step should go on.
     */
    void stepTowards(Vec3 point, long gameTime) {
        hold(new BlockPosTracker(BlockPos.containing(point)), gameTime);
        mob.getMoveControl().setWantedPosition(point.x, point.y, point.z, speed);
    }

    /**
     * Whether something hostile is close enough to run from: a monster that has its eye on this NPC,
     * or whoever hurt it last. A skeleton across the village is not a reason to leave a furnace.
     */
    boolean threatened() {
        // A player's shove is play, not danger.
        if (!(mob.getLastHurtByMob() instanceof Player) && within(mob.getLastHurtByMob())) {
            return true;
        }
        return !mob.level().getEntitiesOfClass(Monster.class, mob.getBoundingBox().inflate(DANGER_RANGE),
                monster -> monster.isAlive() && monster.getTarget() == mob).isEmpty();
    }

    private boolean within(Entity threat) {
        return threat != null
                && threat.isAlive()
                && threat.distanceToSqr(mob) <= DANGER_RANGE * DANGER_RANGE;
    }

    /**
     * Whether the NPC cannot get there at all: no path could be planned, which is sooner and more
     * certain than watching it fail to arrive.
     */
    boolean cannotReach() {
        return pathFailed;
    }

    /** Whether the path she is walking stops short of its goal: the pathfinder's best try, not a way there. */
    boolean partialPath() {
        Path path = mob.getNavigation().getPath();
        return path != null && !path.canReach();
    }

    /** Plans afresh, without walking it, whether a whole way to {@code target} exists from here now. */
    boolean canReachNow(Entity target) {
        // Next to them, as she walks (moveTo plans to within a block), not onto their very block.
        Path path = mob.getNavigation().createPath(target, CLOSE_ENOUGH);
        return path != null && path.canReach();
    }

    /** Whether the NPC has stopped making headway: caught on a fence, or boxed in behind a wall. */
    boolean stuck(long gameTime) {
        return progress.stuck(gameTime);
    }

    void stop() {
        mob.getNavigation().stop();
    }

    /** Starts the clock again, for when a task moves on to a new target. */
    void resetProgress(long gameTime) {
        progress.reset(gameTime);
        pathFailed = false;
        pathTarget = null;
    }
}
