package dev.lohrel.plasticmemories.client.voice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

final class HelperEventTest {
    @Test
    void readsEachEventTheProgramSends() {
        assertEquals(Optional.of(HelperEvent.of(HelperEvent.Kind.READY)), HelperEvent.parse("READY"));
        assertEquals(Optional.of(HelperEvent.of(HelperEvent.Kind.ERROR_MICROPHONE)),
                HelperEvent.parse("ERROR MICROPHONE"));
        assertEquals(Optional.of(HelperEvent.of(HelperEvent.Kind.FLUSHED)), HelperEvent.parse("FLUSHED"));
        assertEquals(Optional.of(new HelperEvent(HelperEvent.Kind.TEXT, "fetch me two apples")),
                HelperEvent.parse("TEXT fetch me two apples"));
    }

    @Test
    void ignoresLinesThatAreNotEvents() {
        assertTrue(HelperEvent.parse("onnxruntime warning: something").isEmpty());
        assertTrue(HelperEvent.parse("ready").isEmpty());
        assertTrue(HelperEvent.parse("").isEmpty());
    }

    @Test
    void heardTextIsCleanedAndBoundedAgain() {
        assertEquals(Optional.of(new HelperEvent(HelperEvent.Kind.TEXT, "hi there")),
                HelperEvent.parse("TEXT hi\u0000 there"));
        assertEquals(256, HelperEvent.parse("TEXT " + "a".repeat(300)).orElseThrow().text().length());
        assertEquals(Optional.of(HelperEvent.of(HelperEvent.Kind.NOTHING)), HelperEvent.parse("TEXT    "));
    }

    @Test
    void anOverlongLineIsNotAnEvent() {
        assertTrue(HelperEvent.parse("TEXT " + "a".repeat(HelperEvent.MAX_LINE)).isEmpty());
    }
}
