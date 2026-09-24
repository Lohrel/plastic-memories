package dev.lohrel.plasticmemories.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class PlaceTest {
    @Test
    void readsThePlaceOutOfAnOrdinaryQuestion() {
        assertEquals(Place.SMITHY, Place.of("Show me where the blacksmith is?"));
        assertEquals(Place.LIBRARY, Place.of("can you take me to the library"));
        assertEquals(Place.TEMPLE, Place.of("Where is the priest?"));
        assertEquals(Place.SMITHY, Place.of("I need new armor, who can help me?"));
    }

    @Test
    void portugueseWithOrWithoutAccents() {
        assertEquals(Place.SMITHY, Place.of("onde fica o ferreiro?"));
        assertEquals(Place.BUTCHER, Place.of("me leva no açougue"));
        assertEquals(Place.BUTCHER, Place.of("me leva no acougue"));
        assertEquals(Place.HOME, Place.of("quero ver onde você dorme"));
    }

    @Test
    void theNpcsOwnHomeWinsOverTheWordsInsideIt() {
        assertEquals(Place.HOME, Place.of("I want to see where you sleep"));
        assertEquals(Place.HOME, Place.of("take me to your house"));
    }

    @Test
    void wholeWordsOnly() {
        // "smithereens" is not a smithy, and "lá" (there) is not "lã" (wool).
        assertEquals(Place.SQUARE, Place.of("blown to smithereens"));
        assertEquals(Place.SQUARE, Place.of("me mostra o que tem lá"));
    }

    @Test
    void nothingNamedMeansTheSquare() {
        assertEquals(Place.SQUARE, Place.of("show me around"));
        assertEquals(Place.SQUARE, Place.of(""));
    }

    @Test
    void namesFromThePacketAreParsedStrictly() {
        assertEquals(Place.LIBRARY, Place.parse("LIBRARY").orElseThrow());
        assertTrue(Place.parse("library").isEmpty());
        assertTrue(Place.parse("../../etc").isEmpty());
    }
}
