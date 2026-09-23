package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Both engines act only on a clear reading. The case this comes from: roleplay narration
 * ("*I give food to the orphans*") read as FOLLOW with the runner-up a tenth behind.
 */
final class FailClosedTest {
    @Test
    void aReadingThatBarelyLeadsAsksForNothing() {
        DecisionAnswer<SkillId> narrow = new DecisionAnswer<>(
                SkillId.FOLLOW, Map.of(SkillId.FOLLOW, 0.43, SkillId.COOK, 0.33, SkillId.NONE, 0.24), 0.10);

        DecisionAnswer<SkillId> checked = DecisionEngine.onlyIfSure(narrow, false);

        assertEquals(SkillId.NONE, checked.choice());
        // The probabilities are kept: what the engine thought is still worth logging and testing.
        assertEquals(narrow.probabilities(), checked.probabilities());
    }

    @Test
    void aClearReadingIsLeftAlone() {
        DecisionAnswer<SkillId> clear = new DecisionAnswer<>(
                SkillId.COOK, Map.of(SkillId.COOK, 0.99, SkillId.NONE, 0.01), 0.98);

        assertEquals(SkillId.COOK, DecisionEngine.onlyIfSure(clear, true).choice());
    }

    @Test
    void doingNothingIsAlwaysAllowed() {
        DecisionAnswer<SkillId> unsure = new DecisionAnswer<>(SkillId.NONE, Map.of(SkillId.NONE, 0.3), 0.01);

        assertEquals(SkillId.NONE, DecisionEngine.onlyIfSure(unsure, false).choice());
    }
}
