package dev.lohrel.plasticmemories.decision;

import java.util.concurrent.CompletableFuture;

/**
 * Decides what an NPC does, so the language model only has to speak (ADR 010). Implementations:
 * weighted rules in Java today, a hosted typed-decision model (Jev) or a local one (Laya) later.
 *
 * <p>Whatever decides, the server still validates every skill request; this only proposes.
 */
public interface DecisionEngine {
    CompletableFuture<DecisionResult> decide(DecisionRequest request);
}
