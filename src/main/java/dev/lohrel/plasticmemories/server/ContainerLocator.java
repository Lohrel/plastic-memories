package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.home.HomeBox;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Finds the containers and furnaces inside given boxes: where she looks for a kind of thing, her home's
 * area or the space around her ({@link HomeContainers}).
 * Only looks at chunks already loaded.
 */
final class ContainerLocator {
    static final int MAX_VISITED_CONTAINERS = 10;

    private ContainerLocator() {
    }

    static boolean supports(Block block) {
        return block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST || block == Blocks.BARREL;
    }

    /** Furnaces and smokers: where cooking happens. Blast furnaces smelt ore, not dinner. */
    static boolean cooksIn(Block block) {
        return block == Blocks.FURNACE || block == Blocks.SMOKER;
    }

    /** The nearest to the NPC first, at most {@link #MAX_VISITED_CONTAINERS}. */
    static List<BlockPos> findIn(ServerLevel level, Mob npc, List<HomeBox> boxes, Predicate<Block> wanted) {
        Set<Long> seen = new HashSet<>();
        List<ContainerCandidate> candidates = new ArrayList<>();
        for (HomeBox box : boxes) {
            for (int chunkX = box.min().getX() >> 4; chunkX <= box.max().getX() >> 4; chunkX++) {
                for (int chunkZ = box.min().getZ() >> 4; chunkZ <= box.max().getZ() >> 4; chunkZ++) {
                    LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
                    if (chunk == null) {
                        continue;
                    }
                    for (BlockPos position : List.copyOf(chunk.getBlockEntities().keySet())) {
                        if (!box.contains(position)) {
                            continue;
                        }
                        BlockState state = level.getBlockState(position);
                        if (!wanted.test(state.getBlock())) {
                            continue;
                        }
                        // Both halves of a double chest map to one position so it's only visited once.
                        BlockPos canonical = canonicalPosition(position, state);
                        if (!seen.add(canonical.asLong())) {
                            continue;
                        }
                        candidates.add(new ContainerCandidate(canonical.getX(), canonical.getY(), canonical.getZ(),
                                npc.distanceToSqr(canonical.getCenter())));
                    }
                }
            }
        }
        return ContainerCandidatePlanner.nearest(candidates, MAX_VISITED_CONTAINERS).stream()
                .map(candidate -> new BlockPos(candidate.x(), candidate.y(), candidate.z()))
                .toList();
    }

    private static BlockPos canonicalPosition(BlockPos position, BlockState state) {
        if (!(state.getBlock() instanceof ChestBlock)
                || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
            return position.immutable();
        }
        BlockPos partner = position.relative(ChestBlock.getConnectedDirection(state));
        return position.asLong() <= partner.asLong() ? position.immutable() : partner.immutable();
    }
}
