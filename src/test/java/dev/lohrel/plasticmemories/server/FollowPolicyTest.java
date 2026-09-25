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
        assertEquals(FollowPolicy.CATCHING_UP, FollowPolicy.speed(square(7.0), Gait.WALKING), "7 blocks: run to catch up");
        assertEquals(FollowPolicy.CATCHING_UP, FollowPolicy.speed(square(7.0), Gait.SNEAKING),
                "even behind a sneaking player");
    }

    private static double square(double distance) {
        return distance * distance;
    }

    /**
     * On the ground a mob pushes with the square of its speed (MoveControl sets both how hard and how
     * far from one value), times her base speed of 0.5; a player pushes 0.1 walking and 0.13 sprinting.
     * She walks at a walk, runs at a sprint, and catches up faster than either: 0.9 was 0.2, twice a
     * walk, the uncanny dash seen in play.
     */
    @Test
    void herPacesMatchAPlayersAndCatchingUpBeatsThem() {
        assertEquals(0.100, push(FollowPolicy.WALKING), 0.005, "walking");
        assertEquals(0.130, push(FollowPolicy.RUNNING), 0.005, "running");
        double catchingUp = push(FollowPolicy.CATCHING_UP) / 0.130;
        assertTrue(catchingUp >= 1.1 && catchingUp <= 1.3, "catching up is " + catchingUp + " times a sprint");
        assertEquals(0.03, push(FollowPolicy.CREEPING), 0.005, "creeping, as a player sneaks");
    }

    private static double push(double speed) {
        return Math.pow(speed * 0.5, 2);
    }
}
