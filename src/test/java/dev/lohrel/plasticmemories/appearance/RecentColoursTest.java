package dev.lohrel.plasticmemories.appearance;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

final class RecentColoursTest {
    @Test
    void theLatestComesFirstAndNoneTwice() {
        RecentColours recent = new RecentColours();
        recent.use(0xFF000001);
        recent.use(0xFF000002);
        recent.use(0xFF000001);

        assertEquals(List.of(0xFF000001, 0xFF000002), recent.list());
    }

    @Test
    void onlyTheLastFewAreKept() {
        RecentColours recent = new RecentColours();
        for (int i = 1; i <= RecentColours.KEPT + 3; i++) {
            recent.use(0xFF000000 | i);
        }
        assertEquals(RecentColours.KEPT, recent.list().size());
        assertEquals(0xFF000000 | (RecentColours.KEPT + 3), recent.list().get(0));
    }

    @Test
    void clearIsNotAColour() {
        RecentColours recent = new RecentColours();
        recent.use(0);
        recent.use(0x00FF0000);
        assertEquals(List.of(), recent.list());
    }
}
