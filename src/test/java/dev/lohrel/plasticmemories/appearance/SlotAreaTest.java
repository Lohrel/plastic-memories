package dev.lohrel.plasticmemories.appearance;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class SlotAreaTest {
    // Pixels by where they are in the 64x64 layout.
    private static final int[] HEAD_FRONT = {10, 10};
    private static final int[] HAT_FRONT = {42, 10};
    private static final int[] TORSO_FRONT = {22, 24};
    private static final int[] RIGHT_ARM_FRONT = {45, 24};
    private static final int[] JACKET_FRONT = {22, 40};
    private static final int[] RIGHT_LEG_FRONT_TOP = {5, 20};
    private static final int[] RIGHT_LEG_FRONT_LOW = {5, 31};
    private static final int[] RIGHT_LEG_SOLE = {9, 17};
    private static final int[] LEFT_TROUSER_LOW = {5, 63};

    private static boolean allows(ItemKind kind, int[] at) {
        return SlotArea.allows(kind, at[0], at[1]);
    }

    @Test
    void aTopDrawsOnTheTorsoAndArmsOnly() {
        assertTrue(allows(ItemKind.TOP, TORSO_FRONT));
        assertTrue(allows(ItemKind.TOP, RIGHT_ARM_FRONT));
        assertTrue(allows(ItemKind.TOP, JACKET_FRONT));
        assertFalse(allows(ItemKind.TOP, HEAD_FRONT));
        assertFalse(allows(ItemKind.TOP, RIGHT_LEG_FRONT_TOP));
    }

    /** Bottom and shoes share the legs: the lowest four rows and the soles are the shoes'. */
    @Test
    void theLegsAreSharedBetweenBottomAndShoes() {
        assertTrue(allows(ItemKind.BOTTOM, RIGHT_LEG_FRONT_TOP));
        assertFalse(allows(ItemKind.BOTTOM, RIGHT_LEG_FRONT_LOW));
        assertFalse(allows(ItemKind.BOTTOM, RIGHT_LEG_SOLE));
        assertTrue(allows(ItemKind.SHOES, RIGHT_LEG_FRONT_LOW));
        assertTrue(allows(ItemKind.SHOES, RIGHT_LEG_SOLE));
        assertTrue(allows(ItemKind.SHOES, LEFT_TROUSER_LOW));
        assertFalse(allows(ItemKind.SHOES, RIGHT_LEG_FRONT_TOP));
    }

    /** A full outfit is top and bottom: it stops above the shoes, which are stacked under it. */
    @Test
    void aFullOutfitIsTopAndBottom() {
        assertTrue(allows(ItemKind.FULL, TORSO_FRONT));
        assertTrue(allows(ItemKind.FULL, RIGHT_LEG_FRONT_TOP));
        assertFalse(allows(ItemKind.FULL, RIGHT_LEG_FRONT_LOW));
        assertFalse(allows(ItemKind.FULL, HEAD_FRONT));
    }

    @Test
    void hairAndHatsDrawOnTheHead() {
        assertTrue(allows(ItemKind.HAIR, HEAD_FRONT));
        assertTrue(allows(ItemKind.HAT, HAT_FRONT));
        assertFalse(allows(ItemKind.HAT, TORSO_FRONT));
    }

    /** The body and accessories may go anywhere: a sword on the back, a bracelet, freckles. */
    @Test
    void theBodyAndAccessoriesGoAnywhere() {
        for (int[] at : new int[][] {HEAD_FRONT, TORSO_FRONT, RIGHT_LEG_SOLE, LEFT_TROUSER_LOW}) {
            assertTrue(allows(ItemKind.ACCESSORY, at));
            assertTrue(allows(ItemKind.SKIN, at));
        }
        assertFalse(allows(ItemKind.ACCESSORY, new int[] {1, 17}), "nothing off the model");
    }

    /** Long hair falls down her back: the back of the torso and jacket is hair's too, the front is not. */
    @Test
    void longHairMayFallDownHerBack() {
        assertTrue(SlotArea.allows(ItemKind.HAIR, 33, 25), "torso back");
        assertTrue(SlotArea.allows(ItemKind.HAIR, 33, 41), "jacket back");
        assertFalse(SlotArea.allows(ItemKind.HAIR, 22, 24), "torso front");
    }
}
