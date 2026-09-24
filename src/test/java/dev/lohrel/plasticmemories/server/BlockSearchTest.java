package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

final class BlockSearchTest {
    private static final BlockPos ORIGIN = new BlockPos(0, 64, 0);

    @Test
    void matchesComeNearestFirst() {
        Set<BlockPos> matches = Set.of(new BlockPos(5, 64, 0), new BlockPos(1, 64, 1), new BlockPos(-3, 64, 0));

        List<BlockPos> found = BlockSearch.nearest(ORIGIN, 8, 2, 1, matches::contains, 10);

        assertEquals(List.of(new BlockPos(1, 64, 1), new BlockPos(-3, 64, 0), new BlockPos(5, 64, 0)), found);
    }

    /**
     * A pond is many matching blocks side by side; four of them are one place, tried four times over.
     * Candidates are kept apart, so a walled-in pond costs one try and the open lake behind it gets one.
     */
    @Test
    void candidatesAreKeptApart() {
        List<BlockPos> pond = new ArrayList<>();
        for (int x = 2; x <= 4; x++) {
            for (int z = 0; z <= 2; z++) {
                pond.add(new BlockPos(x, 64, z));
            }
        }
        BlockPos lake = new BlockPos(12, 64, 0);
        Set<BlockPos> matches = new HashSet<>(pond);
        matches.add(lake);

        List<BlockPos> found = BlockSearch.nearest(ORIGIN, 16, 1, 4, matches::contains, 4);

        assertEquals(2, found.size());
        assertEquals(new BlockPos(2, 64, 0), found.get(0));
        assertEquals(lake, found.get(1));
    }

    @Test
    void theSearchStaysInItsBox() {
        Set<BlockPos> matches = Set.of(new BlockPos(9, 64, 0), new BlockPos(0, 67, 0));

        assertEquals(List.of(), BlockSearch.nearest(ORIGIN, 8, 2, 1, matches::contains, 10));
    }

    /** Only as many are looked for as are wanted: the nearest found first, the search stops there. */
    @Test
    void theSearchStopsOnceItHasEnough() {
        List<BlockPos> tested = new ArrayList<>();
        BlockSearch.nearest(ORIGIN, 8, 1, 1, position -> {
            tested.add(position.immutable());
            return true;
        }, 1);

        assertEquals(List.of(ORIGIN), tested);
    }

    @Test
    void askingForNoneFindsNone() {
        assertEquals(List.of(), BlockSearch.nearest(ORIGIN, 8, 1, 1, position -> true, 0));
    }

    /**
     * Wide searches go chunk by chunk, nearest chunk first; what a column yields may lie elsewhere (a
     * tree's foot, below where it was seen), comes back nearest first, and is kept apart as usual.
     */
    @Test
    void chunksYieldTheirColumnsNearestFirst() {
        Map<Long, BlockPos> found = Map.of(
                BlockPos.asLong(40, 0, 0), new BlockPos(40, 20, 0),
                BlockPos.asLong(0, 0, -3), new BlockPos(0, 90, -3),
                BlockPos.asLong(1, 0, -3), new BlockPos(1, 90, -3));

        List<BlockPos> kept = BlockSearch.nearestByChunk(ORIGIN, 128, 3, 10,
                (chunkX, chunkZ) -> (x, z) -> Optional.ofNullable(found.get(BlockPos.asLong(x, 0, z))));

        assertEquals(List.of(new BlockPos(0, 90, -3), new BlockPos(40, 20, 0)), kept);
    }

    /** A chunk that is not there (not loaded, not running) is skipped, not loaded. */
    @Test
    void missingChunksAreSkipped() {
        List<BlockPos> kept = BlockSearch.nearestByChunk(ORIGIN, 64, 1, 10,
                (chunkX, chunkZ) -> chunkX == 2 && chunkZ == 0 ? null
                        : (x, z) -> x == 40 && z == 5 || x == 60 && z == 5 ? Optional.of(new BlockPos(x, 64, z))
                        : Optional.empty());

        assertEquals(List.of(new BlockPos(60, 64, 5)), kept);
    }

    /** Once enough are found, chunks that can only hold farther ones are not read at all. */
    @Test
    void stopsOnceNothingNearerCanTurnUp() {
        Set<Long> read = new HashSet<>();
        List<BlockPos> kept = BlockSearch.nearestByChunk(ORIGIN, 128, 1, 1, (chunkX, chunkZ) -> {
            read.add(ChunkPos.asLong(chunkX, chunkZ));
            return (x, z) -> x == 1 && z == 1 ? Optional.of(new BlockPos(x, 64, z)) : Optional.empty();
        });

        assertEquals(List.of(new BlockPos(1, 64, 1)), kept);
        assertEquals(Set.of(ChunkPos.asLong(0, 0), ChunkPos.asLong(-1, 0), ChunkPos.asLong(0, -1),
                ChunkPos.asLong(-1, -1)), read, "read chunks beyond the first tree's distance");
    }
}
