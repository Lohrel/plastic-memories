package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.skill.SkillId;
import org.junit.jupiter.api.Test;

final class SkillServerPayloadHandlerTest {
    /**
     * ADR 031, review 2026-11-29: what a player asks next takes over her task for them; what her own reply
     * started never does, whatever the client believed about her being free.
     */
    @Test
    void whatSheStartsHerselfNeverTakesOverATask() {
        assertTrue(SkillServerPayloadHandler.takesOverWhenBusy(SkillId.DANCE, false, true), "the player's next request");
        assertFalse(SkillServerPayloadHandler.takesOverWhenBusy(SkillId.DANCE, true, true), "her own");
        assertTrue(SkillServerPayloadHandler.takesOverWhenBusy(SkillId.STOP, false, false), "stop is always heard");
        assertFalse(SkillServerPayloadHandler.takesOverWhenBusy(SkillId.WAVE, true, false));
    }
}
