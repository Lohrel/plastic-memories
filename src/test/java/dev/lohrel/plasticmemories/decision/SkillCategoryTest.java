package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The first stage narrows the second one's options, so a skill in the wrong kind is unreachable. */
final class SkillCategoryTest {
    @Test
    void everySkillBelongsSomewhere() {
        for (SkillId skill : SkillId.values()) {
            assertEquals(skill == SkillId.NONE, SkillCategory.of(skill) == SkillCategory.TALKING,
                    skill + " is in the wrong kind");
        }
    }

    /** The confusions that motivated this: the thief lives in another category. */
    @Test
    void theSkillsThatStealAnswersAreKeptApart() {
        assertEquals(SkillCategory.PRESENCE, SkillCategory.of(SkillId.WAIT));
        assertEquals(SkillCategory.LABOUR, SkillCategory.of(SkillId.GIVE_FOOD));
        assertEquals(SkillCategory.PRESENCE, SkillCategory.of(SkillId.SIT));
        assertEquals(SkillCategory.SOCIAL, SkillCategory.of(SkillId.DANCE));
    }

    @Test
    void narrowingKeepsOnlyWhatTheNpcCouldDo() {
        List<SkillId> narrowed = SkillCategory.PRESENCE.narrow(SkillId.implemented());

        assertTrue(narrowed.contains(SkillId.FOLLOW));
        assertTrue(narrowed.contains(SkillId.WAIT));
        assertTrue(narrowed.contains(SkillId.STOP), "stopping is about where the NPC is, not work");
        assertTrue(narrowed.contains(SkillId.BATH));
        assertFalse(narrowed.contains(SkillId.COOK));
        assertFalse(narrowed.contains(SkillId.HUG));
    }

    @Test
    void theOptionsAreTheOnesTheModelWasTrainedOn() {
        var criteria = SkillCategory.criteria();

        assertEquals(4, criteria.size());
        assertEquals(List.of("LABOUR", "PRESENCE", "SOCIAL", "TALKING"), List.copyOf(criteria.keySet()));
        assertTrue(criteria.get("TALKING").startsWith("the player is talking"));
    }
}
