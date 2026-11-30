package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Choosing where to go by whether she can get there (ADR 021): the nearest tree behind a wall is no
 * good when a farther one is open. Candidates are tried nearest first, a few at most, each by asking
 * the game's own pathfinder; she never digs or builds her way to one.
 */
final class ReachableTargets {
    /** Each check plans a whole path; a handful keeps a task's start cheap on a shared server. */
    static final int MAX_CHECKS = 4;

    /**
     * What arriving means for a task: standing within {@code reach} blocks of the target (counted as
     * the pathfinder does, block steps), and for work done with the hands, seeing it from there.
     */
    record Arrival(int reach, boolean sight) {
        static Arrival within(int reach) {
            return new Arrival(reach, false);
        }

        static Arrival inSight(int reach) {
            return new Arrival(reach, true);
        }
    }

    private ReachableTargets() {
    }

    /**
     * Starts a task at the nearest candidate she can reach. With no candidate at all, there is nothing
     * to work on (NO_TARGET); with none reachable, she cannot get there (NO_PATH). Either way the first
     * answer already says so (ADR 014), rather than her walking into a wall first.
     */
    static TaskStartResult startAtReachable(Mob mob, List<BlockPos> candidates, Arrival arrival,
                                            Function<BlockPos, NpcTask> task) {
        if (candidates.isEmpty()) {
            return TaskStartResult.failed(SkillResultCode.NO_TARGET);
        }
        return first(candidates, MAX_CHECKS, candidate -> reachable(mob, candidate, arrival))
                .map(target -> TaskStartResult.started(task.apply(target)))
                .orElse(TaskStartResult.failed(SkillResultCode.NO_PATH));
    }

    /** The first of the candidates, in the order given, that passes, trying at most {@code maxChecks}. */
    static <T> Optional<T> first(List<T> byDistance, int maxChecks, Predicate<T> reachable) {
        return byDistance.stream().limit(maxChecks).filter(reachable).findFirst();
    }

    /**
     * Whether the pathfinder plans for her where she is: on the ground or in water, and for our own NPC
     * on a ladder or vine too (NpcWalking). Mid-jump or falling it plans nothing, and drops its path.
     */
    static boolean plansFromHere(Mob mob) {
        return mob.onGround() || mob.isInLiquid() || mob instanceof PlasticNpc && mob.onClimbable();
    }

    /**
     * Whether she can arrive at the target, by the game's pathfinder: true when she already has. The
     * pathfinder plans nothing for a mob in mid-air (a jump, a fall); then the answer is not known,
     * and she tries it, as before this check existed.
     */
    static boolean reachable(Mob mob, BlockPos target, Arrival arrival) {
        if (arrivedFrom(mob, mob.blockPosition(), target, arrival)) {
            return true;
        }
        if (!plansFromHere(mob)) {
            return true;
        }
        Path path = pathTo(mob, target, arrival.reach());
        return path != null && path.canReach() && arrivedFrom(mob, path.getEndNode().asBlockPos(), target, arrival);
    }

    /**
     * A path to within {@code reach} of a block, planned as given. The single-target form of the
     * ground pathfinder lifts a solid target (a log, a chest) to the first open block above its
     * column, the top of a tree, which she could never reach; the set form does not.
     */
    static Path pathTo(Mob mob, BlockPos target, int reach) {
        // The game hands back the path she is already on when asked for the target it last planned for
        // (PathNavigation.createPath), so a second look at the same target mid-stroll got her stroll, ending
        // far off, and a false NO_PATH (game tests, 2026-11-30). Her walk is stopped first: what is planned
        // is always a fresh path, and a task is about to replace the walk anyway.
        mob.getNavigation().stop();
        // Planning also sets the navigation's current target; harmless, as whatever walks next replaces it.
        return mob.getNavigation().createPath(Set.of(target), reach);
    }

    private static boolean arrivedFrom(Mob mob, BlockPos standing, BlockPos target, Arrival arrival) {
        return standing.distManhattan(target) <= arrival.reach() && (!arrival.sight() || sees(mob, standing, target));
    }

    /**
     * Whether, standing there, her eyes see the target's column with nothing solid in between. The
     * column, not the one block: beside a tree, the line to its bottom log meets the log above first,
     * and that is seeing the tree.
     */
    private static boolean sees(Mob mob, BlockPos standing, BlockPos target) {
        Vec3 eyes = Vec3.atBottomCenterOf(standing).add(0, mob.getEyeHeight(), 0);
        BlockHitResult hit = mob.level().clip(new ClipContext(eyes, Vec3.atCenterOf(target),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mob));
        return hit.getType() == HitResult.Type.MISS
                || (hit.getBlockPos().getX() == target.getX() && hit.getBlockPos().getZ() == target.getZ());
    }
}
