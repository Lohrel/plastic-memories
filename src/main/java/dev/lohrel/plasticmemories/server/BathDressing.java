package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.home.Home;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.home.HomeBox;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.BedBlock;

/**
 * Where she changes for the bath (ADR 034 §1.2): at home, in her bedroom, beside a chest there (where
 * clothes are kept, ADR 025), else beside a bed, else in the middle of the room. None away from home or
 * with no bedroom: she changes at the water's edge.
 */
final class BathDressing {
    private BathDressing() {
    }

    /** Her home, when she is inside its outline (ADR 034 §4.1): at home for the bath. */
    static Optional<Home> atHome(ServerLevel level, Mob npc) {
        return HomeContainers.homeOf(level, npc)
                .filter(found -> found.dimension().equals(HomeContainers.dimension(level))
                        && found.contains(npc.blockPosition()));
    }

    static Optional<BlockPos> spot(ServerLevel level, Mob npc) {
        Optional<Home> home = atHome(level, npc);
        if (home.isEmpty() || home.get().boxes(HomeArea.BEDROOM).isEmpty()) {
            return Optional.empty();
        }
        List<HomeBox> bedroom = home.get().boxes(HomeArea.BEDROOM);
        List<BlockPos> chests = ContainerLocator.findIn(level, npc, bedroom, ContainerLocator::supports);
        if (!chests.isEmpty()) {
            return Optional.of(chests.getFirst());
        }
        Optional<BlockPos> bed = bedIn(level, npc, bedroom);
        if (bed.isPresent()) {
            return bed;
        }
        HomeBox room = bedroom.getFirst();
        return Optional.of(new BlockPos((room.min().getX() + room.max().getX()) / 2, room.min().getY(),
                (room.min().getZ() + room.max().getZ()) / 2));
    }

    /** The nearest bed in the room. */
    private static Optional<BlockPos> bedIn(ServerLevel level, Mob npc, List<HomeBox> bedroom) {
        return bedroom.stream()
                .flatMap(box -> BlockPos.betweenClosedStream(box.min(), box.max()).map(BlockPos::immutable))
                .filter(pos -> level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof BedBlock)
                .min(Comparator.comparingDouble(pos -> npc.distanceToSqr(pos.getCenter())));
    }
}
