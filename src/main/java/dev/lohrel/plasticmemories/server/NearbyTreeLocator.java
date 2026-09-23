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
    /** One tree's worth. Enough to be useful, few enough that nobody watches for five minutes. */
    static final int MAX_LOGS = 6;
    /** How far above the topmost log to look for leaves before believing it is a tree. */
    private static final int CANOPY_REACH = 3;

    private NearbyTreeLocator() {
    }

    /** The logs of the nearest tree, bottom first, or empty when there is no tree in reach. */
    static List<BlockPos> findTree(ServerLevel level, Mob npc) {
        BlockPos centre = npc.blockPosition();
        BlockPos nearest = null;
        double nearestDistance = Double.MAX_VALUE;

        for (int dx = -HORIZONTAL_RANGE; dx <= HORIZONTAL_RANGE; dx++) {
            for (int dz = -HORIZONTAL_RANGE; dz <= HORIZONTAL_RANGE; dz++) {
                for (int dy = -VERTICAL_RANGE; dy <= VERTICAL_RANGE; dy++) {
                    BlockPos position = centre.offset(dx, dy, dz);
                    if (level.getChunkSource().getChunkNow(position.getX() >> 4, position.getZ() >> 4) == null
                            || !level.getBlockState(position).is(BlockTags.LOGS)) {
                        continue;
                    }
                    // Only the bottom of a trunk, so the NPC walks to the foot of the tree.
                    if (level.getBlockState(position.below()).is(BlockTags.LOGS) || !hasCanopy(level, position)) {
                        continue;
                    }
                    double distance = npc.distanceToSqr(position.getCenter());
                    if (distance < nearestDistance) {
                        nearestDistance = distance;
                        nearest = position.immutable();
                    }
                }
            }
        }
        return nearest == null ? List.of() : trunk(level, nearest);
    }

    private static List<BlockPos> trunk(ServerLevel level, BlockPos bottom) {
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
