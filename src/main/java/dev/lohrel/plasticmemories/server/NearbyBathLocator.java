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

    /**
     * Every bath inside these boxes (her bathroom): those with a seat in the water first (play,
     * 2026-11-30: on the floor of one-deep water she is nearly under it), then nearest to her (ADR 034 §2).
     */
    static List<BlockPos> within(ServerLevel level, List<dev.lohrel.plasticmemories.home.HomeBox> boxes,
                                 net.minecraft.world.entity.Entity npc) {
        return boxes.stream()
                .flatMap(box -> BlockPos.betweenClosedStream(box.min(), box.max()).map(BlockPos::immutable))
                .filter(position -> isBath(level, position))
                .distinct()
                .sorted(java.util.Comparator.<BlockPos>comparingInt(position -> isSeat(level, position) ? 0 : 1)
                        .thenComparingDouble(position -> npc.distanceToSqr(position.getCenter())))
                .toList();
    }

    /** Shallow water to sit in on its floor, or a seat in the water to sit on. */
    static boolean isBath(ServerLevel level, BlockPos water) {
        return isPlainBath(level, water) || isSeat(level, water);
    }

    /**
     * A seat in the water: a waterlogged bottom slab or upright stairs, or a furniture mod's chair, stool,
     * bench or seat, with room above it. Sat on, the water comes up to her chest, not over her head.
     */
    static boolean isSeat(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        net.minecraft.world.level.block.state.BlockState state = level.getBlockState(pos);
        boolean waterlogged = state.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED)
                && state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED);
        if (!waterlogged) {
            return false;
        }
        BlockPos above = pos.above();
        if (!level.getFluidState(above).isEmpty() || !level.getBlockState(above).getCollisionShape(level, above).isEmpty()) {
            return false;
        }
        if (state.getBlock() instanceof net.minecraft.world.level.block.SlabBlock) {
            return state.getValue(net.minecraft.world.level.block.SlabBlock.TYPE)
                    == net.minecraft.world.level.block.state.properties.SlabType.BOTTOM;
        }
        if (state.getBlock() instanceof net.minecraft.world.level.block.StairBlock) {
            return state.getValue(net.minecraft.world.level.block.StairBlock.HALF)
                    == net.minecraft.world.level.block.state.properties.Half.BOTTOM;
        }
        String name = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        return name.contains("chair") || name.contains("stool") || name.contains("bench") || name.contains("seat");
    }

    /** How high above the water block's floor she sits: on a seat, its top; in plain water, the floor. */
    static double seatHeight(ServerLevel level, BlockPos pos) {
        if (!isSeat(level, pos)) {
            return 0.0;
        }
        net.minecraft.world.phys.shapes.VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
        return shape.isEmpty() ? 0.0 : Math.min(0.75, shape.max(net.minecraft.core.Direction.Axis.Y));
    }

    private static boolean isPlainBath(ServerLevel level, BlockPos water) {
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
