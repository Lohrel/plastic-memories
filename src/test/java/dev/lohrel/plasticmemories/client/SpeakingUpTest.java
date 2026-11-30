package dev.lohrel.plasticmemories.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class SpeakingUpTest {
    private final UUID npc = UUID.randomUUID();
    private final UUID other = UUID.randomUUID();

    @Test
    void atMostOnceAMinuteForEachNpc() {
        SpeakingUp speaking = new SpeakingUp();
        assertTrue(speaking.mayNow(npc, 0));
        speaking.spoke(npc, 0);
        assertFalse(speaking.mayNow(npc, 59_999));
        assertTrue(speaking.mayNow(other, 30_000));
        assertTrue(speaking.mayNow(npc, 60_000));
    }

    @Test
    void whatSheCouldNotSayIsToldOnceWithinTenMinutes() {
        SpeakingUp speaking = new SpeakingUp();
        speaking.keep(npc, "old", 0);
        speaking.keep(npc, "new", 9 * 60_000);
        assertEquals(List.of("new"), speaking.take(npc, 10 * 60_000 + 1));
        assertEquals(List.of(), speaking.take(npc, 10 * 60_000 + 2));
        assertEquals(List.of(), speaking.take(other, 0));
    }

    @Test
    void onlyTheLatestFewAreKept() {
        SpeakingUp speaking = new SpeakingUp();
        for (int i = 0; i < 6; i++) {
            speaking.keep(npc, "fact " + i, i);
        }
        assertEquals(List.of("fact 2", "fact 3", "fact 4", "fact 5"), speaking.take(npc, 10));
    }
}
