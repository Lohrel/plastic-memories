package dev.lohrel.plasticmemories.server;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FluidState;

/**
 * Finds water to bathe in: one block deep, with a floor to sit on and open air above. A fountain, a
 * garden pond, the shallow edge of a river. Deep water is swimming, not bathing, and a villager in
 * it would only bob.
 */
final class NearbyBathLocator {
    static final int HORIZONTAL_RADIUS = 16;
    private static final int VERTICAL_RADIUS = 4;
    /** Apart enough that one pool is one try, not four. */
    static final int POOL_SPACING = 4;

    private NearbyBathLocator() {
    }

    /** The nearest few spots to bathe in, nearest first; she tries them in turn (ReachableTargets). */
    static List<BlockPos> candidates(ServerLevel level, BlockPos origin) {
        return BlockSearch.nearestLoaded(level, origin, HORIZONTAL_RADIUS, VERTICAL_RADIUS, POOL_SPACING,
                position -> isBath(level, position), ReachableTargets.MAX_CHECKS);
    }

    /** Every bath inside these boxes (her bathroom), nearest to her first (ADR 034 §2). */
    static List<BlockPos> within(ServerLevel level, List<dev.lohrel.plasticmemories.home.HomeBox> boxes,
                                 net.minecraft.world.entity.Entity npc) {
        return boxes.stream()
                .flatMap(box -> BlockPos.betweenClosedStream(box.min(), box.max()).map(BlockPos::immutable))
                .filter(position -> isBath(level, position))
                .distinct()
                .sorted(java.util.Comparator.comparingDouble(position -> npc.distanceToSqr(position.getCenter())))
                .toList();
    }

    static boolean isBath(ServerLevel level, BlockPos water) {
        if (!level.isLoaded(water)) {
            return false;
        }
        // Water itself, not a waterlogged fence or stair that happens to hold some.
        if (!level.getBlockState(water).is(Blocks.WATER)) {
            return false;
        }
        FluidState fluid = level.getFluidState(water);
        if (!fluid.is(FluidTags.WATER) || !fluid.isSource()) {
            return false;
        }
        BlockPos floor = water.below();
        BlockPos above = water.above();
        return level.getFluidState(floor).isEmpty()
                && level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP)
                && level.getFluidState(above).isEmpty()
                && level.getBlockState(above).getCollisionShape(level, above).isEmpty();
    }
}
