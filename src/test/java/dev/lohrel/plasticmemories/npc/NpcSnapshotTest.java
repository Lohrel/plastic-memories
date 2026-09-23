package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.Optional;
import org.junit.jupiter.api.Test;

final class NpcSnapshotTest {
    private static final NpcState REAL = new NpcState(
            "farmer", 80, NpcMood.HAPPY, 90, Optional.of("CHOPPING"), NpcDisposition.AGREEABLE, false);

    @Test
    void aPlayerWhoCouldWatchSeesTheRealState() {
        NpcSnapshot snapshot = NpcSnapshot.visibleTo(true, REAL, FoodAvailability.AVAILABLE);

        assertEquals(REAL, snapshot.state());
        assertEquals(FoodAvailability.AVAILABLE, snapshot.foodAvailability());
    }

    /** Out of range, spectating or not allowed to ask: relationship and chore are not theirs to read. */
    @Test
    void everyoneElseLearnsNothingAboutTheNpc() {
        NpcSnapshot snapshot = NpcSnapshot.visibleTo(false, REAL, FoodAvailability.BUSY);

        assertEquals(NpcSnapshot.unknown().state(), snapshot.state());
        assertNotEquals(REAL.relationship(), snapshot.state().relationship());
        assertEquals(Optional.empty(), snapshot.state().currentActivity());
    }
}
