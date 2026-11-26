package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Objects;

/**
 * The answers for one turn: whether they comply, what they were asked for, and how it reads.
 *
 * @param beyond   something was asked for that no skill covers ("build me a house"): nothing is done,
 *                 and she says it is beyond her rather than chatting past it
 * @param disputed the decision models disagreed whether anything was asked at all (ADR 028)
 */
public record DecisionResult(
        DecisionAnswer<Compliance> compliance, DecisionAnswer<SkillId> intent, DecisionAnswer<Tone> tone,
        boolean beyond, boolean disputed) {
    public DecisionResult {
        Objects.requireNonNull(compliance, "compliance");
        Objects.requireNonNull(intent, "intent");
        Objects.requireNonNull(tone, "tone");
    }

    public DecisionResult(DecisionAnswer<Compliance> compliance, DecisionAnswer<SkillId> intent,
                          DecisionAnswer<Tone> tone) {
        this(compliance, intent, tone, false, false);
    }

    public DecisionResult(DecisionAnswer<Compliance> compliance, DecisionAnswer<SkillId> intent,
                          DecisionAnswer<Tone> tone, boolean beyond) {
        this(compliance, intent, tone, beyond, false);
    }

    /** The same answer, read as a request beyond her. */
    public DecisionResult beyondHer() {
        return new DecisionResult(compliance, intent, tone, true, disputed);
    }

    /** The same answer, marked as one the decision models disagreed on (ADR 028). */
    public DecisionResult disputedByModels() {
        return new DecisionResult(compliance, intent, tone, beyond, true);
    }

    /** True when a skill should actually be requested from the server. */
    public boolean actsOnSkill() {
        return compliance.choice() == Compliance.OBEY && intent.choice() != SkillId.NONE;
    }
}
