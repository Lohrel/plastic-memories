package dev.lohrel.plasticmemories.server;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TintedGlassBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Somewhere to sit near the player (ADR 035 §1, §2): upright stairs (facing away from their back), bottom
 * slabs (facing the player), the long side of a bed (facing out), and furniture mods' chairs, stools,
 * benches, sofas, couches and seats (facing their way, else the player). Free, with room above, within
 * eight blocks of the player, the nearest to them first.
 */
final class SeatFinder {
    static final int AROUND_PLAYER = 8;
    private static final int UP_OR_DOWN = 3;

    /**
     * @param block  the seat's block
     * @param sitAt  where her feet go, seated
     * @param facing which way her body faces, in degrees (yaw); empty: toward the player
     */
    record Seat(BlockPos block, Vec3 sitAt, Optional<Float> facing) {
    }

    private SeatFinder() {
    }

    /** Seats near the player, the nearest to them first; for watching the sky, only those that see it. */
    static List<Seat> near(ServerLevel level, Entity player, Mob npc, boolean underTheSky) {
        BlockPos centre = player.blockPosition();
        List<Seat> seats = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-AROUND_PLAYER, -UP_OR_DOWN, -AROUND_PLAYER),
                centre.offset(AROUND_PLAYER, UP_OR_DOWN, AROUND_PLAYER))) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            seat(level, pos.immutable(), player.position())
                    .filter(seat -> roomAbove(level, seat.block()) && free(level, seat, npc))
                    .filter(seat -> !underTheSky || seesTheSky(level, seat.block()))
                    .ifPresent(seats::add);
        }
        seats.sort(Comparator.comparingDouble(seat -> seat.sitAt().distanceToSqr(player.position())));
        return seats;
    }

    /** The seat this block is, if it is one: where she sits on it and which way she faces. */
    static Optional<Seat> seat(ServerLevel level, BlockPos pos, Vec3 player) {
        BlockState state = level.getBlockState(pos);
        Vec3 centre = Vec3.atBottomCenterOf(pos);
        if (state.getBlock() instanceof StairBlock) {
            if (state.getValue(StairBlock.HALF) != Half.BOTTOM) {
                return Optional.empty();
            }
            // The back is the way the stair faces: she sits with it behind her, a little forward on the step.
            Direction front = state.getValue(StairBlock.FACING).getOpposite();
            return Optional.of(new Seat(pos, centre.add(front.getStepX() * 0.15, 0.5, front.getStepZ() * 0.15),
                    Optional.of(front.toYRot())));
        }
        if (state.getBlock() instanceof SlabBlock) {
            return state.getValue(SlabBlock.TYPE) == SlabType.BOTTOM
                    ? Optional.of(new Seat(pos, centre.add(0, 0.5, 0), Optional.empty())) : Optional.empty();
        }
        if (state.getBlock() instanceof BedBlock) {
            // On the long side nearer the player, facing out from the bed.
            Direction along = state.getValue(BedBlock.FACING);
            Direction left = along.getClockWise();
            Direction side = player.subtract(centre).dot(new Vec3(left.getStepX(), 0, left.getStepZ())) >= 0
                    ? left : left.getOpposite();
            return Optional.of(new Seat(pos, centre.add(side.getStepX() * 0.3, 0.5625, side.getStepZ() * 0.3),
                    Optional.of(side.toYRot())));
        }
        String name = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if (name.contains("chair") || name.contains("stool") || name.contains("bench") || name.contains("sofa")
                || name.contains("couch") || name.contains("seat")) {
            var shape = state.getCollisionShape(level, pos);
            double height = shape.isEmpty() ? 0.5 : Math.min(1.0, shape.max(Direction.Axis.Y));
            Optional<Float> facing = state.hasProperty(HorizontalDirectionalBlock.FACING)
                    ? Optional.of(state.getValue(HorizontalDirectionalBlock.FACING).toYRot()) : Optional.empty();
            return Optional.of(new Seat(pos, centre.add(0, height, 0), facing));
        }
        return Optional.empty();
    }

    /** Room for her sitting: nothing solid in the block above the seat. */
    private static boolean roomAbove(ServerLevel level, BlockPos pos) {
        BlockPos above = pos.above();
        return level.getBlockState(above).getCollisionShape(level, above).isEmpty();
    }

    /** Nobody on it: no one standing there, and no one's seat (another NPC sitting). */
    private static boolean free(ServerLevel level, Seat seat, Mob npc) {
        AABB space = new AABB(seat.block()).expandTowards(0, 1, 0);
        return level.getEntities(npc, space, entity -> entity instanceof LivingEntity
                || entity instanceof ArmorStand && entity.getTags().contains(NpcSeat.TAG)).isEmpty();
    }

    /**
     * The sky above the seat, for watching it: nothing between but air and what lets light through, or a
     * roof of glass (glass, stained glass, panes; tinted glass hides the sky) (ADR 035 §2.3).
     */
    static boolean seesTheSky(ServerLevel level, BlockPos pos) {
        int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
        for (int y = pos.getY() + 1; y < top; y++) {
            BlockPos above = new BlockPos(pos.getX(), y, pos.getZ());
            BlockState state = level.getBlockState(above);
            boolean clear = state.getCollisionShape(level, above).isEmpty() && state.getFluidState().isEmpty();
            // Barriers are invisible: the sky shows through them as through air.
            boolean glass = state.is(net.minecraft.world.level.block.Blocks.BARRIER)
                    || state.getBlock() instanceof TransparentBlock && !(state.getBlock() instanceof TintedGlassBlock)
                    || state.getBlock() instanceof IronBarsBlock && BuiltInRegistries.BLOCK.getKey(state.getBlock())
                    .getPath().contains("glass");
            if (!clear && !glass) {
                return false;
            }
        }
        return true;
    }
}
