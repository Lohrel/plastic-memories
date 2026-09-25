package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Decides what kind of thing was asked for, then hands the question to the skill engine with only
 * that kind's skills on the table. Used when the router is not installed; with it, the full cascade
 * (HybridDecisionEngine) runs instead.
 *
 * <p>It costs about 44 MB and 20 ms, and shares the tokenizer with the skill model, which is the
 * expensive part.
 */
public final class CoarseDecisionEngine implements DecisionEngine {
    /**
     * The exported first stage (coarse-v7) is narrower than the skill model: five options, less
     * text. The head is the question and the five descriptions.
     */
    static final int SEQUENCE_LENGTH = 256;
    static final int HEAD_LENGTH = 176;
    static final int OPTION_SLOTS = 5;

    private final OptionScorer gate;
    private final DecisionEngine skills;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "plastic-memories-categories");
        thread.setDaemon(true);
        return thread;
    });

    CoarseDecisionEngine(OptionScorer gate, DecisionEngine skills) {
        this.gate = gate;
        this.skills = skills;
    }

    @Override
    public String describe() {
        return "the model, reading the category first";
    }

    @Override
    public CompletableFuture<DecisionResult> decide(DecisionRequest request) {
        // Off the caller's thread: the request is usually completed by a packet, on the thread
        // that draws the game, and twenty milliseconds there is a visible hitch.
        return CompletableFuture.supplyAsync(() -> readOrNull(request.playerMessage()), worker)
                .thenCompose(category -> category == null
                        // A first stage that will not run must not cost the player their answer.
                        ? skills.decide(request)
                        : narrowAndDecide(request, category));
    }

    private SkillCategory readOrNull(String message) {
        try {
            Map<String, Double> probabilities = gate.probabilities(message, SkillCategory.criteria());
            return SkillCategory.valueOf(probabilities.entrySet().stream().max(Map.Entry.comparingByValue())
                    .orElseThrow().getKey());
        } catch (Exception | LinkageError failure) {
            return null;
        }
    }

    private CompletableFuture<DecisionResult> narrowAndDecide(DecisionRequest request, SkillCategory category) {
        List<SkillId> narrowed = category.narrow(request.availableSkills());
        if (category == SkillCategory.TALKING || category == SkillCategory.BEYOND || narrowed.isEmpty()) {
            // Nothing was asked for, or nothing she could do, so nothing is offered: the skill
            // engine still answers, and with no skills on the table it can only say so.
            CompletableFuture<DecisionResult> nothing =
                    skills.decide(new DecisionRequest(request.state(), request.playerMessage(), List.of()));
            return category == SkillCategory.BEYOND ? nothing.thenApply(DecisionResult::beyondHer) : nothing;
        }
        return skills.decide(new DecisionRequest(request.state(), request.playerMessage(), narrowed));
    }

    @Override
    public void close() {
        worker.shutdownNow();
        // A decision still running must finish before its session closes under it, in native code.
        try {
            worker.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        for (Object stage : new Object[] {gate, skills}) {
            if (stage instanceof AutoCloseable closeable) {
                try {
                    closeable.close();
                } catch (Exception ignored) {
                    // Closing a stage that already failed is not worth reporting.
                }
            }
        }
    }
}
