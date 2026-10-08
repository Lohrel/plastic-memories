package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class CookContainerSearchProgressTest {
    @Test
    void examinesEachCandidateForSixtyTicksUntilFoodIsPickedUp() {
        ContainerSearchProgress progress = new ContainerSearchProgress(2, 60);

        assertEquals(ContainerSearchProgress.Phase.MOVING, progress.phase());
        assertEquals(0, progress.currentIndex().orElseThrow());

        progress.arrived(100L);
        assertFalse(progress.readyToInspect(159L));
        assertTrue(progress.readyToInspect(160L));
        progress.inspected(false);

        assertEquals(ContainerSearchProgress.Phase.MOVING, progress.phase());
        assertEquals(1, progress.currentIndex().orElseThrow());

        progress.arrived(200L);
        progress.inspected(true);
        assertEquals(ContainerSearchProgress.Phase.CARRYING, progress.phase());
    }

    @Test
    void pathFailureAdvancesWithoutExaminingTheUnreachableContainer() {
        ContainerSearchProgress progress = new ContainerSearchProgress(2, 60);

        progress.pathFailed();

        assertEquals(ContainerSearchProgress.Phase.MOVING, progress.phase());
        assertEquals(1, progress.currentIndex().orElseThrow());
    }

    @Test
    void driftingAwayDuringExaminationRetriesTheSameContainer() {
        ContainerSearchProgress progress = new ContainerSearchProgress(1, 60);

        progress.arrived(100L);
        progress.interactionInterrupted();

        assertEquals(ContainerSearchProgress.Phase.MOVING, progress.phase());
        assertEquals(0, progress.currentIndex().orElseThrow());
    }

    /** Every container looked in, fewer found than asked: she brings what she found. */
    @Test
    void whatWasFoundIsCarriedOnceEveryContainerIsSeen() {
        ContainerSearchProgress progress = new ContainerSearchProgress(1, 60);
        progress.arrived(100L);
        progress.inspected(false);
        assertEquals(ContainerSearchProgress.Phase.EXHAUSTED, progress.phase());

        progress.carryWhatWasFound();

        assertEquals(ContainerSearchProgress.Phase.CARRYING, progress.phase());
    }
}
