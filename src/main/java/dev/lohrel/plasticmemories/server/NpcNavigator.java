package dev.lohrel.plasticmemories.server;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * Walking, for skills that need the NPC to go somewhere.
 *
 * <p>A villager decides where to walk from its brain, and the behaviour that owns that decision
 * stops the navigation whenever its own walk target ends, which it does constantly while the
 * villager goes about its day. A path set straight on the navigation is therefore thrown away a
 * tick or two later, and the NPC stands still next to the chest it was told to open. Setting the
 * brain's walk target instead is what sticks, and it comes with the village's own pathfinding,
 * doors and all.
 *
 * <p>Tasks tick after the brain does, so a target set here wins over whatever the villager decided
 * for itself this tick.
 *
 * <p>Our own NPC (ADR 015) has no brain to argue with: it walks by its navigation directly, and the
 * questions below ("is it threatened", "can it not get there") are answered from the world instead
 * of from memories it does not have.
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
    /** When the current target was set; older complaints belong to a target already given up on. */
    private long targetSetAt = Long.MIN_VALUE;
    /** For an NPC without a brain: whether the last path asked for could not be found. */
    private boolean pathFailed;
    /** For an NPC without a brain: where the current path leads, and when it was planned. */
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
        Brain<?> brain = mob.getBrain();
        if (targetSetAt == Long.MIN_VALUE) {
            targetSetAt = gameTime;
        }
        if (brain.checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)) {
            brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(target, speed, CLOSE_ENOUGH));
            if (brain.checkMemory(MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED)) {
                brain.setMemory(MemoryModuleType.LOOK_TARGET, target);
            }
        } else {
            planPath(target.currentPosition(), gameTime);
        }
        Vec3 position = mob.position();
        progress.record(position.x, position.y, position.z, gameTime);
    }

    /**
     * For an NPC without a brain, which walks by its navigation directly. The pathfinder refuses to
     * plan while the NPC is mid-jump or stepping down, and would drop the path it has too, so planning
     * waits until it lands (ReachableTargets.plansFromHere); that refusal is not "cannot get there".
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

    /**
     * Keeps the NPC where it is, watching something. A villager with nothing telling it where to be
     * wanders off within a second or two, which reads as fidgeting when it is supposed to be
     * standing over a furnace waiting for dinner.
     */
    void waitAt(BlockPos focus, long gameTime) {
        hold(new BlockPosTracker(focus), gameTime);
    }

    /** The same, watching a person: their face, not the block they stand on. */
    void waitAt(Entity focus, long gameTime) {
        hold(new EntityTracker(focus, true), gameTime);
    }

    private void hold(PositionTracker focus, long gameTime) {
        Brain<?> brain = mob.getBrain();
        // Standing still is not being stuck: the clock for the next walk starts from here.
        resetProgress(gameTime);
        if (threatened()) {
            // Something is on them. Whatever they were asked to stand and do can wait: keeping the
            // walk target erased here would hold them still while it closed the distance.
            return;
        }
        if (brain.checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)) {
            // Erased every tick: whatever the villager decided for itself is undone before it gets
            // anywhere, and the walking behaviour stops the moment its target is gone.
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
        }
        if (brain.checkMemory(MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED)) {
            brain.setMemory(MemoryModuleType.LOOK_TARGET, focus);
        } else {
            Vec3 looking = focus.currentPosition();
            mob.getLookControl().setLookAt(looking.x, looking.y, looking.z);
        }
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
     * Whether something hostile is close enough to run from. The villager's own senses already
     * track the nearest one; this only asks how near it is, because a skeleton across the village
     * is not a reason to walk away from a furnace.
     */
    boolean threatened() {
        Brain<?> brain = mob.getBrain();
        if (brain.checkMemory(MemoryModuleType.NEAREST_HOSTILE, MemoryStatus.REGISTERED)
                && brain.checkMemory(MemoryModuleType.HURT_BY, MemoryStatus.REGISTERED)) {
            return within(brain.getMemory(MemoryModuleType.NEAREST_HOSTILE).orElse(null))
                    || within(brain.getMemory(MemoryModuleType.HURT_BY).map(damage -> damage.getEntity()).orElse(null));
        }
        // No senses of its own to ask: look for a monster that has its eye on this NPC, or whoever
        // hurt it last. A player's shove is play, not danger.
        if (!(mob.getLastHurtByMob() instanceof Player) && within(mob.getLastHurtByMob())) {
            return true;
        }
        return !mob.level().getEntitiesOfClass(Monster.class, mob.getBoundingBox().inflate(DANGER_RANGE),
                monster -> monster.isAlive() && monster.getTarget() == mob).isEmpty();
    }

    private boolean within(net.minecraft.world.entity.Entity threat) {
        return threat != null
                && threat.isAlive()
                && threat.distanceToSqr(mob) <= DANGER_RANGE * DANGER_RANGE;
    }

    /**
     * Whether the NPC cannot get there at all. The walking behaviour works this out while computing
     * its path, which is sooner and more certain than watching the NPC fail to arrive.
     */
    boolean cannotReach() {
        Brain<?> brain = mob.getBrain();
        if (!brain.checkMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE, MemoryStatus.REGISTERED)) {
            return pathFailed;
        }
        return brain.getMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE)
                .map(since -> since >= targetSetAt)
                .orElse(false);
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
        Brain<?> brain = mob.getBrain();
        if (brain.checkMemory(MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED)) {
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
        }
        forgetComplaint(brain);
        mob.getNavigation().stop();
    }

    /** Starts the clock again, for when a task moves on to a new target. */
    void resetProgress(long gameTime) {
        progress.reset(gameTime);
        targetSetAt = gameTime;
        pathFailed = false;
        pathTarget = null;
        forgetComplaint(mob.getBrain());
    }

    private void forgetComplaint(Brain<?> brain) {
        if (brain.checkMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE, MemoryStatus.REGISTERED)) {
            brain.eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
        }
    }
}
