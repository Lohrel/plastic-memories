package dev.lohrel.plasticmemories.server;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Mob;

/**
 * Finds a tree worth cutting near an NPC.
 *
 * <p>The hard part is not finding logs, it is not cutting down someone's house. A log only counts
 * when there are leaves above the column it belongs to, which is true of trees and almost never
 * true of a wall, a floor or a roof beam. The player's own permissions are checked again before
 * every single block is broken; this only decides where to walk.
 */
final class NearbyTreeLocator {
    static final int HORIZONTAL_RANGE = 16;
    static final int VERTICAL_RANGE = 6;
    /** Apart enough that the four trunk blocks of a big tree count as one tree, not four tries. */
    private static final int TREE_SPACING = 3;
    /** One tree's worth. Enough to be useful, few enough that nobody watches for five minutes. */
    static final int MAX_LOGS = 6;
    /** How far above the topmost log to look for leaves before believing it is a tree. */
    private static final int CANOPY_REACH = 3;

    private NearbyTreeLocator() {
    }

    /** The bottoms of the nearest few trees, nearest first; she tries them in turn (ReachableTargets). */
    static List<BlockPos> trees(ServerLevel level, Mob npc) {
        return BlockSearch.nearestLoaded(level, npc.blockPosition(), HORIZONTAL_RANGE, VERTICAL_RANGE, TREE_SPACING,
                position -> isTreeBottom(level, position), ReachableTargets.MAX_CHECKS);
    }

    /** The bottom of a trunk, so she walks to the foot of the tree, with leaves above it. */
    private static boolean isTreeBottom(ServerLevel level, BlockPos position) {
        return level.getBlockState(position).is(BlockTags.LOGS)
                && !level.getBlockState(position.below()).is(BlockTags.LOGS)
                && hasCanopy(level, position);
    }

    /** The logs of the tree standing on this bottom, bottom first. */
    static List<BlockPos> trunk(ServerLevel level, BlockPos bottom) {
        List<BlockPos> logs = new ArrayList<>();
        BlockPos position = bottom;
        while (logs.size() < MAX_LOGS && level.getBlockState(position).is(BlockTags.LOGS)) {
            logs.add(position.immutable());
            position = position.above();
        }
        return List.copyOf(logs);
    }

    /** Leaves above the trunk: what tells a tree from a log cabin. */
    private static boolean hasCanopy(ServerLevel level, BlockPos bottom) {
        BlockPos position = bottom;
        for (int height = 0; height < MAX_LOGS + CANOPY_REACH; height++) {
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
