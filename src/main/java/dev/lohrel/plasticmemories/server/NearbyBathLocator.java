package dev.lohrel.plasticmemories.server;

import java.util.Optional;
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

    private NearbyBathLocator() {
    }

    static Optional<BlockPos> nearest(ServerLevel level, BlockPos origin) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = -VERTICAL_RADIUS; dy <= VERTICAL_RADIUS; dy++) {
            for (int dx = -HORIZONTAL_RADIUS; dx <= HORIZONTAL_RADIUS; dx++) {
                for (int dz = -HORIZONTAL_RADIUS; dz <= HORIZONTAL_RADIUS; dz++) {
                    cursor.setWithOffset(origin, dx, dy, dz);
                    double distance = origin.distSqr(cursor);
                    if (distance < bestDistance && isBath(level, cursor)) {
                        best = cursor.immutable();
                        bestDistance = distance;
                    }
                }
            }
        }
        return Optional.ofNullable(best);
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
