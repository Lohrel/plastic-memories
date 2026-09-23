package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class MovementProgressTest {
    @Test
    void anNpcThatKeepsMovingIsNeverStuck() {
        MovementProgress progress = new MovementProgress(100);

        for (int tick = 0; tick < 500; tick++) {
            progress.record(tick * 0.1, 64, 0, tick);
            assertFalse(progress.stuck(tick), "walking at 0.1 blocks a tick is not stuck");
        }
    }

    /** Shuffling on the spot is the usual failure: no error, no arrival, just a villager vibrating. */
    @Test
    void shufflingOnTheSpotCountsAsStuck() {
        MovementProgress progress = new MovementProgress(100);
        progress.record(10, 64, 10, 0);

        for (int tick = 1; tick <= 100; tick++) {
            progress.record(10 + (tick % 2) * 0.2, 64, 10, tick);
        }

        assertFalse(progress.stuck(100), "exactly at the limit is not yet over it");
        assertTrue(progress.stuck(101));
    }

    @Test
    void aStepForwardStartsTheClockAgain() {
        MovementProgress progress = new MovementProgress(100);
        progress.record(0, 64, 0, 0);
        progress.record(0, 64, 0, 90);
        progress.record(3, 64, 0, 95);

        assertFalse(progress.stuck(180), "it moved at tick 95, so 180 is only 85 ticks of standing");
        assertTrue(progress.stuck(196));
    }

    @Test
    void nothingIsStuckBeforeItHasMoved() {
        MovementProgress progress = new MovementProgress(100);

        assertFalse(progress.stuck(10_000), "a task that has not started walking cannot be stuck");
    }

    @Test
    void resettingForgetsTheOldTarget() {
        MovementProgress progress = new MovementProgress(100);
        progress.record(0, 64, 0, 0);
        progress.record(0, 64, 0, 200);
        assertTrue(progress.stuck(200));

        progress.reset(200);

        assertFalse(progress.stuck(250));
    }
}
