package dev.lohrel.plasticmemories.appearance;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class ColourMathTest {
    @Test
    void pureColoursHaveTheirHues() {
        assertEquals(0xFFFF0000, ColourMath.fromHsv(0, 1, 1, 1));
        assertEquals(0xFF00FF00, ColourMath.fromHsv(120, 1, 1, 1));
        assertEquals(0xFF0000FF, ColourMath.fromHsv(240, 1, 1, 1));
        assertEquals(0xFFFFFFFF, ColourMath.fromHsv(77, 0, 1, 1));
        assertEquals(0xFF000000, ColourMath.fromHsv(77, 0.5f, 0, 1));
    }

    @Test
    void aColourSurvivesTheRoundTrip() {
        for (int argb : new int[] {0xFF64412D, 0x80ECC8AA, 0xFF466E96, 0xFF3C8C46, 0xFF7F7F7F}) {
            float[] hsv = ColourMath.toHsv(argb);
            assertEquals(argb, ColourMath.fromHsv(hsv[0], hsv[1], hsv[2], hsv[3]), Integer.toHexString(argb));
        }
    }

    @Test
    void opacityIsKept() {
        assertEquals(0x80, ColourMath.fromHsv(0, 1, 1, 128 / 255f) >>> 24);
    }

    @Test
    void lighteningAndDarkeningMoveTowardWhiteAndBlack() {
        int base = 0xFF808080;
        assertEquals(true, (ColourMath.lighten(base) & 0xFF) > 0x80);
        assertEquals(true, (ColourMath.darken(base) & 0xFF) < 0x80);
        assertEquals(0x80, ColourMath.darken(0x80808080) >>> 24);
    }

    /** Near black or white, a shade still moves every channel that is not there yet. */
    @Test
    void shadingNeverStallsNearTheEnds() {
        assertEquals(0xFF000000 | 0x020202, ColourMath.darken(0xFF030303));
        assertEquals(0xFFFFFFFF, ColourMath.lighten(0xFFFEFEFE));
        assertEquals(0xFF000000, ColourMath.darken(0xFF000000));
    }

    @Test
    void oddInputsStillGiveAColour() {
        assertEquals(ColourMath.fromHsv(0, 1, 1, 1), ColourMath.fromHsv(360, 1, 1, 1));
        assertEquals(ColourMath.fromHsv(350, 1, 1, 1), ColourMath.fromHsv(-10, 1, 1, 1));
        ColourMath.fromHsv(Float.NaN, Float.NaN, Float.NaN, Float.NaN);
    }
}
