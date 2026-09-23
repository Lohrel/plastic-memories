package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class FollowPolicyTest {
    @Test
    void startsWalkingOnlyWhenTrailingButKeepsGoingUntilClose() {
        // Hysteresis: without it the NPC stutters between walking and stopping at the boundary.
        assertFalse(FollowPolicy.shouldCatchUp(square(4.0), false), "4 blocks behind is close enough to stand still");
        assertTrue(FollowPolicy.shouldCatchUp(square(6.0), false), "6 blocks behind should start them walking");
        assertTrue(FollowPolicy.shouldCatchUp(square(4.0), true), "already walking, keep closing to 3");
        assertFalse(FollowPolicy.shouldCatchUp(square(2.0), true), "close enough now, stop");
    }

    @Test
    void farEnoughAwayCountsAsLost() {
        assertFalse(FollowPolicy.lost(square(40.0)));
        assertTrue(FollowPolicy.lost(square(60.0)));
    }

    private static double square(double distance) {
        return distance * distance;
    }
}
