package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.server.FollowPolicy.Gait;
import org.junit.jupiter.api.Test;

final class FollowPolicyTest {
    @Test
    void startsWalkingOnlyWhenTrailingButKeepsGoingUntilClose() {
        // Hysteresis: without it the NPC stutters between walking and stopping at the boundary.
        assertFalse(FollowPolicy.shouldCatchUp(square(2.5), false), "2.5 blocks behind is close enough to stand still");
        assertTrue(FollowPolicy.shouldCatchUp(square(4.0), false), "4 blocks behind should start them walking");
        assertTrue(FollowPolicy.shouldCatchUp(square(2.5), true), "already walking, keep closing to 2");
        assertFalse(FollowPolicy.shouldCatchUp(square(1.5), true), "close enough now, stop");
    }

    /**
     * Lost only well past where she can be called from (64): a follow asked from 62 blocks away, the
     * player still walking off, is not lost a moment later.
     */
    @Test
    void farEnoughAwayCountsAsLost() {
        assertFalse(FollowPolicy.lost(square(70.0)));
        assertTrue(FollowPolicy.lost(square(81.0)));
    }

    @Test
    void keepsThePlayersPaceWhenClose() {
        assertEquals(FollowPolicy.WALKING, FollowPolicy.speed(square(3.0), Gait.WALKING));
        assertEquals(FollowPolicy.RUNNING, FollowPolicy.speed(square(3.0), Gait.SPRINTING));
        assertEquals(FollowPolicy.CREEPING, FollowPolicy.speed(square(3.0), Gait.SNEAKING));
    }

    @Test
    void runsOnlyOnceFallenBehind() {
        assertEquals(FollowPolicy.WALKING, FollowPolicy.speed(square(5.5), Gait.WALKING), "5.5 blocks: still walking");
        assertEquals(FollowPolicy.RUNNING, FollowPolicy.speed(square(7.0), Gait.WALKING), "7 blocks: run to catch up");
        assertEquals(FollowPolicy.RUNNING, FollowPolicy.speed(square(7.0), Gait.SNEAKING), "even behind a sneaking player");
    }

    private static double square(double distance) {
        return distance * distance;
    }
}
