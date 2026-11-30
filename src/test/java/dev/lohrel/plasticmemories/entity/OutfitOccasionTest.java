package dev.lohrel.plasticmemories.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lohrel.plasticmemories.npc.Occasion;
import org.junit.jupiter.api.Test;

final class OutfitOccasionTest {
    @Test
    void sheWearsEverydayUnlessSomethingElseIsGoingOn() {
        OutfitOccasion occasion = new OutfitOccasion();

        assertEquals(Occasion.EVERYDAY, occasion.next(false, false, false));
        assertEquals(Occasion.BATHWEAR, occasion.next(true, false, false));
        assertEquals(Occasion.SLEEPWEAR, occasion.next(false, true, false));
        assertEquals(Occasion.EVERYDAY, new OutfitOccasion().next(false, false, false));
    }

    /** Sitting in her bath is bathing, not swimming, though the water is deep enough to swim in. */
    @Test
    void theBathWinsOverTheWater() {
        assertEquals(Occasion.BATHWEAR, new OutfitOccasion().next(true, false, true));
    }

    /** Along a shore she steps in and out of deep water: the swimwear stays on for a few seconds. */
    @Test
    void swimwearStaysOnForAWhileAfterTheWater() {
        OutfitOccasion occasion = new OutfitOccasion();
        assertEquals(Occasion.SWIMWEAR, occasion.next(false, false, true));

        for (int tick = 1; tick < OutfitOccasion.SWIM_HOLD_TICKS; tick++) {
            assertEquals(Occasion.SWIMWEAR, occasion.next(false, false, false), "tick " + tick);
        }
        assertEquals(Occasion.EVERYDAY, occasion.next(false, false, false));
        assertEquals(Occasion.SWIMWEAR, occasion.next(false, false, true), "back in: on again at once");
    }

    /** Out of the water and straight into the bath: no swimwear in the bath. */
    @Test
    void theBathEndsTheSwim() {
        OutfitOccasion occasion = new OutfitOccasion();
        occasion.next(false, false, true);

        assertEquals(Occasion.BATHWEAR, occasion.next(true, false, false));
        assertEquals(Occasion.EVERYDAY, occasion.next(false, false, false));
    }
}
