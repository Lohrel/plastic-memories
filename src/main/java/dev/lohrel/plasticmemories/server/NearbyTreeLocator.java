package dev.lohrel.plasticmemories.server;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Finds a tree worth cutting around an NPC, up to 128 blocks away.
 *
 * <p>The hard part is not finding logs, it is not cutting down someone's house. A log only counts
 * when there are leaves above the column it belongs to, which is true of trees and almost never
 * true of a wall, a floor or a roof beam. The player's own permissions are checked again before
 * every single block is broken; this only decides where to walk.
 */
final class NearbyTreeLocator {
    /** How far she looks for a tree, sideways; she walks there and brings the wood back. */
    static final int RANGE = 128;
    /** Close by, every block is looked at, trees under cover too; beyond it, trees in the open. */
    private static final int NEAR_RANGE = 16;
    private static final int NEAR_VERTICAL_RANGE = 6;
    /** Apart enough that the four trunk blocks of a big tree count as one tree, not four tries. */
    private static final int TREE_SPACING = 3;
    /** How tall a trunk may be before leaves must show: a jungle giant's, with room to spare. */
    private static final int MAX_TRUNK = 32;
    /** How far above the topmost log to look for leaves before believing it is a tree. */
    private static final int CANOPY_REACH = 3;
    /** How far up or down a far tree may be: up the hill, not up the mountain. */
    private static final int MAX_RISE = 32;
    /** How deep and wide a crown may be, looked at from its leaves, for the trunk to be found under it. */
    private static final int CROWN_DEPTH = 8;
    private static final int CROWN_REACH = 3;

    private NearbyTreeLocator() {
    }

    /**
     * The bottoms of the nearest few trees within {@code range} of her, nearest first; she tries them
     * in turn (ReachableTargets).
     */
    static List<BlockPos> trees(ServerLevel level, Mob npc, int range) {
        BlockPos origin = npc.blockPosition();
        int wanted = ReachableTargets.MAX_CHECKS;
        List<BlockPos> near = BlockSearch.nearestLoaded(level, origin, Math.min(range, NEAR_RANGE), NEAR_VERTICAL_RANGE,
                TREE_SPACING, position -> isTreeBottom(level, position), wanted);
        if (range <= NEAR_RANGE || near.size() >= wanted) {
            return near;
        }
        List<BlockPos> far = BlockSearch.nearestOnSurface(level, origin, range, TREE_SPACING,
                top -> footBelow(level, top).filter(foot -> Math.abs(foot.getY() - origin.getY()) <= MAX_RISE), wanted);
        // Both searches find the trees close by; one tree's trunk blocks are one try, whichever found it.
        List<BlockPos> both = new ArrayList<>(near);
        both.addAll(far);
        both.sort(Comparator.comparingDouble(foot -> foot.distSqr(origin)));
        List<BlockPos> kept = new ArrayList<>();
        for (BlockPos foot : both) {
            if (kept.size() < wanted
                    && kept.stream().noneMatch(other -> other.distSqr(foot) < TREE_SPACING * TREE_SPACING)) {
                kept.add(foot);
            }
        }
        return kept;
    }

    /**
     * The foot of the tree the player is looking at ("cut that tree down"), its trunk or its crown, if
     * it is one and within {@code range} of her; found by the server from where the player stands and faces.
     */
    static Optional<BlockPos> lookedAt(ServerLevel level, ServerPlayer player, Mob npc, int range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0f).scale(PlayerSight.REACH));
        // Blocks only: a tree across a river is still the tree being pointed at.
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE,
                player));
        if (hit.getType() == HitResult.Type.MISS) {
            return Optional.empty();
        }
        BlockPos position = hit.getBlockPos();
        if (level.getBlockState(position).is(BlockTags.LEAVES)) {
            position = trunkUnder(level, position).orElse(position);
        }
        return footBelow(level, position).filter(foot -> Math.abs(foot.getX() - npc.getBlockX()) <= range
                && Math.abs(foot.getZ() - npc.getBlockZ()) <= range
                && Math.abs(foot.getY() - npc.getBlockY()) <= MAX_RISE);
    }

    /** The log nearest under a leaf of a crown, looking a little down and to the sides. */
    private static Optional<BlockPos> trunkUnder(ServerLevel level, BlockPos leaf) {
        for (int depth = 0; depth <= CROWN_DEPTH; depth++) {
            BlockPos layer = leaf.below(depth);
            Optional<BlockPos> log = BlockPos.betweenClosedStream(layer.offset(-CROWN_REACH, 0, -CROWN_REACH),
                            layer.offset(CROWN_REACH, 0, CROWN_REACH))
                    .filter(position -> level.getBlockState(position).is(BlockTags.LOGS))
                    .min(Comparator.comparingDouble(position -> position.distSqr(layer)))
                    .map(BlockPos::immutable);
            if (log.isPresent()) {
                return log;
            }
        }
        return Optional.empty();
    }

    /** From a log, down its column to the foot, if that is a tree's foot. */
    private static Optional<BlockPos> footBelow(ServerLevel level, BlockPos log) {
        if (!level.getBlockState(log).is(BlockTags.LOGS)) {
            return Optional.empty();
        }
        BlockPos position = log;
        for (int height = 0; height < MAX_TRUNK && level.getBlockState(position.below()).is(BlockTags.LOGS); height++) {
            position = position.below();
        }
        return isTreeBottom(level, position) ? Optional.of(position) : Optional.empty();
    }

    /**
     * The foot of a trunk, standing on the ground with leaves above it. A branch hanging over air is
     * part of a tree, not the foot of another.
     */
    private static boolean isTreeBottom(ServerLevel level, BlockPos position) {
        return level.getBlockState(position).is(BlockTags.LOGS)
                && TreeShape.standsOnGround(level, position)
                && hasCanopy(level, position);
    }

    /** Leaves above the trunk: what tells a tree from a log cabin. */
    private static boolean hasCanopy(ServerLevel level, BlockPos bottom) {
        BlockPos position = bottom;
        for (int height = 0; height < MAX_TRUNK + CANOPY_REACH; height++) {
            position = position.above();
            if (level.getBlockState(position).is(BlockTags.LEAVES)) {
                return true;
            }
            if (!level.getBlockState(position).is(BlockTags.LOGS)) {
                // Ran off the top of the column without meeting leaves.
                return level.getBlockState(position.above()).is(BlockTags.LEAVES);
            }
        }
        return false;
    }
}
