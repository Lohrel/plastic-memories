package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.lohrel.plasticmemories.home.HomeArea;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

final class HomeContentsTest {
    @Test
    void aListHoldsTheLargestCountsFirstAndAtMostSoMany() {
        List<HomeContents.Stack> many = IntStream.range(0, HomeContents.MAX_KINDS + 5)
                .mapToObj(i -> new HomeContents.Stack("minecraft:item_" + i, i + 1)).toList();

        List<HomeContents.Stack> kept = HomeContents.largestFirst(many);

        assertEquals(HomeContents.MAX_KINDS, kept.size());
        assertEquals(HomeContents.MAX_KINDS + 5, kept.get(0).count());
    }

    @Test
    void aStackHasSomething() {
        assertThrows(IllegalArgumentException.class, () -> new HomeContents.Stack("minecraft:apple", 0));
    }

    @Test
    void knowingNothingIsTheDefault() {
        assertEquals(HomeContents.Access.UNKNOWN, HomeContents.unknown().access());
        assertEquals(Map.of(), HomeContents.unknown().areas());
        assertEquals(List.of(), HomeContents.unknown().carried());
    }

    @Test
    void anAreaWithNothingIsKeptAsEmpty() {
        HomeContents contents = new HomeContents(HomeContents.Access.MEMBER, List.of(),
                Map.of(HomeArea.KITCHEN, List.of()));
        assertEquals(List.of(), contents.areas().get(HomeArea.KITCHEN));
    }
}
