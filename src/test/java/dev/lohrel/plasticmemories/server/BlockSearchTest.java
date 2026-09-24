package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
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
}
