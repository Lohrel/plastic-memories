package dev.lohrel.plasticmemories.server;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Chopping a tree log by log from the ground, as a player does (ADR 027 §1): from the bottom up, the
 * lowest wood first, from beside the trunk, then from where it stood, looking up; a leaf, a vine or a
 * cocoa pod in the way of her aim she clears first, as a player would. She takes on only a tree she can
 * finish: each block of its wood within reach of somewhere she could stand once the wood below it is
 * cut, and seen from there past nothing but what she may clear. She neither climbs nor builds (ADR 027
 * §3, step 7), so nothing she starts is left floating.
 */
final class TreeChopping {
    /** How far out from the wood she may stand: a player's reach, rounded down. */
    private static final int AROUND = 3;
    /** The ground around a tree may be a block above or below its foot. */
    private static final int GROUND_STEP = 1;
    /** How many leaves or vines one after another she would clear to get at a log. */
    private static final int MAX_CLEARED_IN_LINE = 6;

    private TreeChopping() {
    }

    /** The tree's wood still standing, lowest first. */
    static List<BlockPos> standing(BlockGetter level, TreeShape.Tree tree) {
        return tree.logs().stream()
                .filter(log -> tree.wood().test(level.getBlockState(log)))
                .sorted(Comparator.comparingInt(BlockPos::getY))
                .toList();
    }

    /** What may be in her way that she clears as a player would: the tree's own leaves, never placed ones; vines; cocoa. */
    static boolean clearable(BlockState state) {
        if (state.is(BlockTags.LEAVES)) {
            return !state.hasProperty(LeavesBlock.PERSISTENT) || !state.getValue(LeavesBlock.PERSISTENT);
        }
        return state.is(Blocks.VINE) || state.is(Blocks.COCOA);
    }

    /**
     * What to cut next from where she stands: wood at the lowest height still standing that she reaches
     * and sees, else what she may clear in the way of one she reaches. Empty when neither, from here.
     *
     * @param avoid blocks in the way she may not clear (refused): never offered
     */
    static Optional<BlockPos> next(Mob body, List<BlockPos> standing, Set<BlockPos> avoid) {
        Level level = body.level();
        Vec3 eyes = body.getEyePosition();
        List<BlockPos> lowest = lowest(standing);
        for (BlockPos log : lowest) {
            if (NpcReach.reaches(eyes, log) && inTheWay(level, eyes, log, body).isEmpty()) {
                return Optional.of(log);
            }
        }
        for (BlockPos log : lowest) {
            Optional<BlockPos> clear = towards(level, eyes, log, body, avoid);
            if (clear.isPresent()) {
                return clear;
            }
        }
        return Optional.empty();
    }

    /**
     * What she works first, from these eyes, to get at a block: the block itself when she sees it, else the
     * first of what is in the way that she sees, following her aim back towards her past what she may
     * clear, as a player clears leaf after leaf. Empty when the block is out of reach or something she may
     * not clear is in the way.
     */
    static Optional<BlockPos> towards(Level level, Vec3 eyes, BlockPos block, Entity viewer, Set<BlockPos> avoid) {
        if (!NpcReach.reaches(eyes, block)) {
            return Optional.empty();
        }
        BlockPos target = block;
        for (int cleared = 0; cleared <= MAX_CLEARED_IN_LINE; cleared++) {
            Optional<BlockPos> blocker = inTheWay(level, eyes, target, viewer);
            if (blocker.isEmpty()) {
                return Optional.of(target);
            }
            BlockPos in = blocker.get();
            if (avoid.contains(in) || !clearable(level.getBlockState(in)) || !NpcReach.reaches(eyes, in)) {
                return Optional.empty();
            }
            target = in;
        }
        return Optional.empty();
    }

    /**
     * Where to stand to cut on: the spot nearest her from which she reaches wood at the lowest height and
     * either sees it or has only something she may clear in the way. Empty when there is none.
     */
    static Optional<BlockPos> spot(Mob body, TreeShape.Tree tree, List<BlockPos> standing, Set<BlockPos> unreachable,
                                   Set<BlockPos> avoid) {
        Level level = body.level();
        List<BlockPos> lowest = lowest(standing);
        List<BlockPos> spots = candidates(tree, lowest).stream()
                .filter(at -> !unreachable.contains(at) && standable(level, at, Set.of()))
                .sorted(Comparator.comparingDouble(at -> at.distToCenterSqr(body.position())))
                .toList();
        for (BlockPos at : spots) {
            Vec3 eyes = NpcReach.eyesAt(body, at);
            for (BlockPos log : lowest) {
                if (towards(level, eyes, log, body, avoid).isPresent()) {
                    return Optional.of(at);
                }
            }
        }
        return Optional.empty();
    }

    /**
     * Whether all of the tree can be cut from the ground: each block of its wood within reach of a spot
     * she could stand on once the wood below it is cut, and seen from there past nothing but that wood and
     * what she may clear. The highest is tried first, so a tall tree is turned down at once.
     */
    static boolean finishable(BlockGetter level, TreeShape.Tree tree, float eyeHeight) {
        for (BlockPos log : tree.logs()) {
            Set<BlockPos> cut = new LinkedHashSet<>();
            for (BlockPos other : tree.logs()) {
                if (other.getY() < log.getY()) {
                    cut.add(other);
                }
            }
            boolean reached = candidates(tree, List.of(log)).stream()
                    .filter(at -> standable(level, at, cut))
                    .map(at -> Vec3.atBottomCenterOf(at).add(0, eyeHeight, 0))
                    .anyMatch(eyes -> NpcReach.reaches(eyes, log) && seenPast(level, eyes, log, cut));
            if (!reached) {
                return false;
            }
        }
        return true;
    }

    /**
     * A leaf or vine that something lies on, under any part of it: a drop on a leaf's edge lies on that
     * leaf though its middle hangs over air. Never one in {@code avoid}.
     */
    static Optional<BlockPos> clearableUnder(BlockGetter level, AABB box, Set<BlockPos> avoid) {
        for (double x : new double[] {box.minX, box.maxX}) {
            for (double z : new double[] {box.minZ, box.maxZ}) {
                BlockPos under = BlockPos.containing(x, box.minY - 0.2, z);
                if (clearable(level.getBlockState(under)) && !avoid.contains(under)) {
                    return Optional.of(under);
                }
            }
        }
        return Optional.empty();
    }

    /** The wood at the lowest height still standing: cut before anything above it. */
    private static List<BlockPos> lowest(List<BlockPos> standing) {
        if (standing.isEmpty()) {
            return List.of();
        }
        int bottom = standing.get(0).getY();
        return standing.stream().filter(log -> log.getY() == bottom).toList();
    }

    /** The first block a player's aim from these eyes meets on the way to the log; empty when it is the log. */
    static Optional<BlockPos> inTheWay(Level level, Vec3 eyes, BlockPos log, Entity viewer) {
        BlockHitResult hit = level.clip(new ClipContext(eyes, Vec3.atCenterOf(log), ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, viewer));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(log)
                ? Optional.empty() : Optional.of(hit.getBlockPos().immutable());
    }

    /**
     * Seen from these eyes once {@code cut} is gone and what she may clear is cleared: every block on the
     * line is cut, without an outline, or clearable within her reach. Any other block with an outline counts
     * as in the way, though the line might pass beside its shape: a tree is turned down rather than left
     * half cut.
     */
    private static boolean seenPast(BlockGetter level, Vec3 eyes, BlockPos log, Set<BlockPos> cut) {
        Boolean seen = BlockGetter.traverseBlocks(eyes, Vec3.atCenterOf(log), log, (target, at) -> {
            if (at.equals(target)) {
                return true;
            }
            if (cut.contains(at)) {
                return null;
            }
            BlockState state = level.getBlockState(at);
            if (state.getShape(level, at).isEmpty() || clearable(state) && NpcReach.reaches(eyes, at)) {
                return null;
            }
            return Boolean.FALSE;
        }, target -> true);
        return seen;
    }

    /** Every place around the wood's columns, at the foot's height give or take a block. */
    private static Set<BlockPos> candidates(TreeShape.Tree tree, Collection<BlockPos> logs) {
        int ground = tree.foot().getY();
        Set<BlockPos> columns = new LinkedHashSet<>();
        for (BlockPos log : logs) {
            columns.add(new BlockPos(log.getX(), ground, log.getZ()));
        }
        Set<BlockPos> spots = new LinkedHashSet<>();
        for (BlockPos column : columns) {
            for (int dx = -AROUND; dx <= AROUND; dx++) {
                for (int dz = -AROUND; dz <= AROUND; dz++) {
                    for (int dy = -GROUND_STEP; dy <= GROUND_STEP; dy++) {
                        spots.add(column.offset(dx, dy, dz));
                    }
                }
            }
        }
        return spots;
    }

    /**
     * Room to stand, two blocks high, on solid ground, out of water and fire. Wood in {@code cut} is room,
     * being cut by then, but never ground.
     */
    static boolean standable(BlockGetter level, BlockPos at, Set<BlockPos> cut) {
        BlockPos below = at.below();
        return room(level, at, cut) && room(level, at.above(), cut) && !cut.contains(below)
                && level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    private static boolean room(BlockGetter level, BlockPos at, Set<BlockPos> cut) {
        if (cut.contains(at)) {
            return true;
        }
        BlockState state = level.getBlockState(at);
        return state.getCollisionShape(level, at).isEmpty() && state.getFluidState().isEmpty()
                && !state.is(BlockTags.FIRE);
    }
}
