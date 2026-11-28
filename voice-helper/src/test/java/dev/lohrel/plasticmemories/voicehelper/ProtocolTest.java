package dev.lohrel.plasticmemories.voicehelper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

final class ProtocolTest {
    @Test
    void readsTheCommandsTheModSends() {
        assertEquals(Optional.of(Protocol.Command.PUSH_START), Protocol.command("PUSH_START"));
        assertEquals(Optional.of(Protocol.Command.DETECT_OFF), Protocol.command(" DETECT_OFF \r"));
        assertEquals(Optional.of(Protocol.Command.FLUSH), Protocol.command("FLUSH"));
        assertTrue(Protocol.command("push_start").isEmpty());
        assertTrue(Protocol.command("TEXT hello").isEmpty());
    }

    @Test
    void heardTextIsOneLineWithoutControlCharacters() {
        assertEquals("TEXT fetch me two apples", Protocol.text(" fetch\nme\ttwo  apples\u0007 "));
    }

    @Test
    void heardTextFitsAChatLine() {
        String line = Protocol.text("a".repeat(400));

        assertEquals("TEXT " + "a".repeat(Protocol.MAX_TEXT), line);
    }

    @Test
    void nothingHeardIsNothing() {
        assertEquals("NOTHING", Protocol.text("  \n "));
    }
}
