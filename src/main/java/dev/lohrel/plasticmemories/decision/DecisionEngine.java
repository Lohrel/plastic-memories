package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.concurrent.CompletableFuture;

/**
 * Decides what an NPC does, so the language model only has to speak (ADR 010). Implementations:
 * weighted rules in Java today, a hosted typed-decision model (Jev) or a local one (Laya) later.
 *
 * <p>Whatever decides, the server still validates every skill request; this only proposes.
 */
public interface DecisionEngine extends AutoCloseable {
    CompletableFuture<DecisionResult> decide(DecisionRequest request);

    /** How the player is told which engine is live, by {@code /plasticmemories decision}. */
    default String describe() {
        return "the built-in rules";
    }

    /** Most engines hold nothing; the ones with a model and a tokenizer behind them do. */
    @Override
    default void close() {
    }

    /**
     * A reading that is not clear enough becomes "nothing was asked for", so an NPC never acts on a
     * guess. Each backend decides what clear enough means: the rules engine scores only the skills
     * whose phrases matched, while the model spreads its answer over every option it was offered,
     * so the same number would mean different things.
     */
    static DecisionAnswer<SkillId> onlyIfSure(DecisionAnswer<SkillId> intent, boolean sure) {
        if (intent.choice() == SkillId.NONE || sure) {
            return intent;
        }
        return new DecisionAnswer<>(SkillId.NONE, intent.probabilities(), intent.confidence());
    }
}
