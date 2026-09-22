package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Objects;

/** The three answers for one turn: whether they comply, what they were asked for, and how it reads. */
public record DecisionResult(
        DecisionAnswer<Compliance> compliance, DecisionAnswer<SkillId> intent, DecisionAnswer<Tone> tone) {
    public DecisionResult {
        Objects.requireNonNull(compliance, "compliance");
        Objects.requireNonNull(intent, "intent");
        Objects.requireNonNull(tone, "tone");
    }

    /** True when a skill should actually be requested from the server. */
    public boolean actsOnSkill() {
        return compliance.choice() == Compliance.OBEY && intent.choice() != SkillId.NONE;
    }
}
