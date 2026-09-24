package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

final class BlinkingTest {
    private static int closedTicks(UUID npc, int ticks) {
        int closed = 0;
        for (long tick = 0; tick < ticks; tick++) {
            closed += Blinking.closed(npc, tick) ? 1 : 0;
        }
        return closed;
    }

    /** About one blink of three ticks every five seconds: closed a few percent of the time, never stuck. */
    @Test
    void theEyesAreMostlyOpen() {
        UUID npc = UUID.fromString("7a0c7a3e-1111-4222-8333-944455556666");
        int closed = closedTicks(npc, 20 * 60);

        assertTrue(closed > 20 && closed < 120, "closed " + closed + " ticks in a minute");
    }

    @Test
    void neighboursDoNotBlinkTogether() {
        UUID one = UUID.fromString("00000000-0000-0000-0000-000000000001");
        UUID two = UUID.fromString("00000000-0000-0000-0000-000000000002");
        int together = 0;
        for (long tick = 0; tick < 20 * 60; tick++) {
            together += Blinking.closed(one, tick) && Blinking.closed(two, tick) ? 1 : 0;
        }
        assertTrue(together < closedTicks(one, 20 * 60), "they blink in step");
    }
}
