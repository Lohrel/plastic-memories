package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The first stage narrows what comes after it, so a skill in the wrong kind is unreachable. */
final class SkillCategoryTest {
    @Test
    void everySkillBelongsToExactlyOneKind() {
        for (SkillId skill : SkillId.values()) {
            long kinds = List.of(SkillCategory.values()).stream().filter(kind -> kind.holds(skill)).count();
            assertEquals(SkillId.retired().contains(skill) ? 0 : 1, kinds, skill + " belongs to " + kinds + " kinds");
        }
        assertTrue(SkillCategory.TALKING.holds(SkillId.NONE));
    }

    /** The confusions that motivated this: the thief lives in another category. */
    @Test
    void theSkillsThatStealAnswersAreKeptApart() {
        assertTrue(SkillCategory.COMPANY.holds(SkillId.WAIT));
        assertTrue(SkillCategory.WORK.holds(SkillId.GIVE_FOOD));
        assertTrue(SkillCategory.COMPANY.holds(SkillId.SIT));
        assertTrue(SkillCategory.AFFECTION.holds(SkillId.DANCE));
    }

    @Test
    void narrowingKeepsOnlyWhatTheNpcCouldDo() {
        List<SkillId> narrowed = SkillCategory.COMPANY.narrow(SkillId.implemented());

        assertTrue(narrowed.contains(SkillId.FOLLOW));
        assertTrue(narrowed.contains(SkillId.STOP), "stopping is about where the NPC is, not work");
        assertTrue(narrowed.contains(SkillId.BATH));
        assertFalse(narrowed.contains(SkillId.COOK));
        assertFalse(narrowed.contains(SkillId.HUG));
    }

    @Test
    void beyondHoldsNoSkill() {
        assertEquals(List.of(), SkillCategory.BEYOND.narrow(List.of(SkillId.values())));
    }

    /** A retired skill is never one the server runs. */
    @Test
    void retiredSkillsAreNeverRun() {
        for (SkillId skill : SkillId.retired()) {
            assertTrue(!SkillId.implemented().contains(skill), skill + " is retired but still implemented");
        }
    }
}
