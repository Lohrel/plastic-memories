package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class PartPixelsTest {
    private static byte[] painted(int red) {
        byte[] pixels = new byte[PartPixels.BYTES];
        pixels[0] = (byte) red;
        pixels[3] = (byte) 255;
        return pixels;
    }

    @Test
    void aPartIsNamedByItsPixels() {
        String name = PartPixels.idOf(painted(200));

        assertTrue(PartPixels.isDrawnId(name), name);
        assertEquals(name, PartPixels.idOf(painted(200)));
        assertNotEquals(name, PartPixels.idOf(painted(201)));
    }

    /** Colour hidden under full transparency is invisible, so it does not make a different part. */
    @Test
    void invisibleColourDoesNotChangeTheName() {
        byte[] hidden = painted(200);
        hidden[4] = (byte) 90;

        assertEquals(PartPixels.idOf(painted(200)), PartPixels.idOf(hidden));
        assertEquals(0, PartPixels.canonical(hidden)[4]);
    }

    @Test
    void onlyA64By64PartIsAccepted() {
        assertThrows(IllegalArgumentException.class, () -> PartPixels.idOf(new byte[100]));
    }

    @Test
    void namesThatAreNotDrawnPartsAreRecognised() {
        assertFalse(PartPixels.isDrawnId("tunic"));
        assertFalse(PartPixels.isDrawnId("c:1234"));
        assertFalse(PartPixels.isDrawnId("c:" + "G".repeat(32)));
        assertFalse(PartPixels.isDrawnId(null));
    }
}
