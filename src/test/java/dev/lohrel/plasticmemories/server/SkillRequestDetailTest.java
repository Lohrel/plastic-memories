package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.skill.SkillId;
import org.junit.jupiter.api.Test;

final class SkillRequestDetailTest {
    @Test
    void onlyShowMeTakesAnArgumentAndOnlyAKnownPlace() {
        assertTrue(SkillServerPayloadHandler.validDetail(SkillId.SHOW_ME, "LIBRARY"));
        assertTrue(SkillServerPayloadHandler.validDetail(SkillId.SHOW_ME, ""));
        assertTrue(SkillServerPayloadHandler.validDetail(SkillId.HUG, ""));
        assertFalse(SkillServerPayloadHandler.validDetail(SkillId.SHOW_ME, "library"));
        assertFalse(SkillServerPayloadHandler.validDetail(SkillId.WAIT, "LIBRARY"),
                "an argument on a skill that takes none is a request this build never made");
    }
}
