package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class NpcStateMappingTest {
    @Test
    void moodScalesOntoOurRange() {
        assertEquals(NpcMood.HAPPY, NpcStateMapping.mood(100, 100));
        assertEquals(NpcMood.MISERABLE, NpcStateMapping.mood(-100, 100));
        assertEquals(NpcMood.NEUTRAL, NpcStateMapping.mood(0, 100));
        assertEquals(NpcMood.CONTENT, NpcStateMapping.mood(25, 50));
        // A mod that reports no range at all must not make every NPC miserable.
        assertEquals(NpcMood.NEUTRAL, NpcStateMapping.mood(5, 0));
    }

    @Test
    void personalitiesMapToTemperaments() {
        assertEquals(NpcDisposition.AGREEABLE, NpcStateMapping.disposition("FRIENDLY"));
        assertEquals(NpcDisposition.DIFFICULT, NpcStateMapping.disposition("crabby"));
        assertEquals(NpcDisposition.NEUTRAL, NpcStateMapping.disposition("unassigned"));
        assertEquals(NpcDisposition.NEUTRAL, NpcStateMapping.disposition(null));
    }

    @Test
    void energyFallsWithPesteringWorkAndNightfall() {
        assertEquals(100, NpcStateMapping.energy(0, false, false));
        assertTrue(NpcStateMapping.energy(6, false, false) < NpcStateMapping.energy(1, false, false));
        assertTrue(NpcStateMapping.energy(0, true, false) < 100);
        assertTrue(NpcStateMapping.energy(0, false, true) < NpcStateMapping.energy(0, true, false));
        assertEquals(0, NpcStateMapping.energy(100, true, true), "energy never goes below zero");
    }

    @Test
    void relationshipIsClampedToOurRange() {
        assertEquals(100, NpcStateMapping.relationship(500, 100));
        assertEquals(-100, NpcStateMapping.relationship(-500, 100));
        assertEquals(50, NpcStateMapping.relationship(50, 100));
        assertEquals(0, NpcStateMapping.relationship(10, 0));
    }
}
