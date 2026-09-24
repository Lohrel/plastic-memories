package dev.lohrel.plasticmemories.appearance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

final class HexColourTest {
    @Test
    void sixDigitsAreAnOpaqueColour() {
        assertEquals(0xFF64412D, HexColour.parse("#64412D"));
        assertEquals(0xFF64412D, HexColour.parse("64412d"));
    }

    @Test
    void eightDigitsCarryTheirOwnAlpha() {
        assertEquals(0x8064412D, HexColour.parse("#8064412D"));
    }

    @Test
    void anythingElseIsNotAColour() {
        assertNull(HexColour.parse("#123"));
        assertNull(HexColour.parse("red"));
        assertNull(HexColour.parse(""));
    }

    @Test
    void opaqueColoursAreWrittenWithSixDigits() {
        assertEquals("#64412D", HexColour.format(0xFF64412D));
        assertEquals("#8064412D", HexColour.format(0x8064412D));
    }
}
