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
        HomeContents home = new HomeContents(HomeContents.Access.NO_HOME, java.util.List.of(), java.util.Map.of());
        NpcSnapshot snapshot = NpcSnapshot.visibleTo(true, REAL, home);

        assertEquals(REAL, snapshot.state());
        assertEquals(home, snapshot.home());
    }

    /** Out of range, spectating or not allowed to ask: relationship and chore are not theirs to read. */
    @Test
    void everyoneElseLearnsNothingAboutTheNpc() {
        NpcSnapshot snapshot = NpcSnapshot.visibleTo(false, REAL,
                new HomeContents(HomeContents.Access.MEMBER, java.util.List.of(), java.util.Map.of()));

        assertEquals(NpcSnapshot.unknown().state(), snapshot.state());
        assertNotEquals(REAL.relationship(), snapshot.state().relationship());
        assertEquals(Optional.empty(), snapshot.state().currentActivity());
        assertEquals(HomeContents.Access.UNKNOWN, snapshot.home().access());
    }
}
