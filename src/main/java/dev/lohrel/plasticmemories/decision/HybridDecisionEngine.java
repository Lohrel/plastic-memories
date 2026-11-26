package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * The decision cascade as measured best on real play lines (ADR 014): 0.938 against 0.890 before.
 *
 * <ol>
 *   <li>The gate reads whether anything is asked for at all: its category, or TALKING or BEYOND.</li>
 *   <li>If something is, the router picks the group, among all twelve. If the router thinks the
 *       line is just talk, or beyond her, the models disagree: nothing is done unless the reply LLM,
 *       asked because they disagreed (ADR 028), chooses otherwise. The router reads talk too, for this.</li>
 *   <li>The skill model picks among that group's skills (two groups' when the router is unsure),
 *       built or not; a skill not built yet is recognised and answered as not yet possible.</li>
 * </ol>
 *
 * <p>Each model is best at a different step, which is why they are combined this way: the gate at
 * telling talk from requests, the router at the group. All three share one tokenizer.
 */
final class HybridDecisionEngine implements DecisionEngine {
    static final String INSTRUCTIONS = OptionModel.INSTRUCTIONS;
    /** The router's answer below this: offer the runner-up group's skills too, rather than bet on one. */
    private static final double WIDEN_BELOW = 0.6;
    private static final Map<String, String> ROUTES;

    static {
        Map<String, String> routes = new LinkedHashMap<>();
        for (SkillGroup group : SkillGroup.values()) {
            routes.put(group.name(), group.description());
        }
        routes.put(SkillCategory.TALKING.name(), SkillCategory.TALKING.description());
        routes.put(SkillCategory.BEYOND.name(), SkillCategory.BEYOND.description());
        ROUTES = Collections.unmodifiableMap(routes);
    }

    private final OptionScorer gate;
    private final OptionScorer route;
    private final DecisionEngine skills;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "plastic-memories-cascade");
        thread.setDaemon(true);
        return thread;
    });

    HybridDecisionEngine(OptionScorer gate, OptionScorer route, DecisionEngine skills) {
        this.gate = gate;
        this.route = route;
        this.skills = skills;
    }

    /** The router's options: every group, and talk and beyond her. */
    static Map<String, String> routes() {
        return ROUTES;
    }

    @Override
    public String describe() {
        return "the model: talk or request, then the group, then the skill";
    }

    @Override
    public CompletableFuture<DecisionResult> decide(DecisionRequest request) {
        // Off the caller's thread: the request is usually completed by a packet, on the thread that
        // draws the game, and two stages there would be a visible hitch.
        return CompletableFuture.supplyAsync(() -> offerOrNull(request), worker)
                .thenCompose(offer -> offer == null
                        // A stage that will not run must not cost the player their answer.
                        ? skills.decide(request)
                        : skills.decide(new DecisionRequest(request.state(), request.playerMessage(), offer.skills()))
                                .thenApply(result -> offer.beyond() ? result.beyondHer() : result)
                                .thenApply(result -> offer.disputed() ? result.disputedByModels() : result));
    }

    /**
     * What the skill model is offered, whether the line was read as a request beyond her, and whether
     * the gate and the router disagreed that anything was asked (ADR 028: the reply LLM then chooses).
     */
    private record Offer(List<SkillId> skills, boolean beyond, boolean disputed) {
        static final Offer TALK = new Offer(List.of(), false, false);
        static final Offer BEYOND = new Offer(List.of(), true, false);

        Offer inDispute() {
            return new Offer(skills, beyond, true);
        }
    }

    private Offer offerOrNull(DecisionRequest request) {
        try {
            return offer(request);
        } catch (Exception | LinkageError failure) {
            return null;
        }
    }

    /** The skills to offer the skill model; none when nothing is asked for, or nothing she could do. */
    private Offer offer(DecisionRequest request) throws Exception {
        String category = best(gate.probabilities(request.playerMessage(), SkillCategory.criteria()));
        if (category.equals(SkillCategory.TALKING.name()) || category.equals(SkillCategory.BEYOND.name())) {
            Offer answer = category.equals(SkillCategory.TALKING.name()) ? Offer.TALK : Offer.BEYOND;
            // The router reads talk too, only to find a dispute: two of the five lines the LLM put
            // right on the play set were ones the gate heard as talk and the router as a request.
            return routerHearsARequest(request) ? answer.inDispute() : answer;
        }
        List<Map.Entry<String, Double>> ranked = new ArrayList<>(
                route.probabilities(request.playerMessage(), ROUTES).entrySet());
        ranked.sort(Map.Entry.<String, Double>comparingByValue().reversed());
        if (ranked.isEmpty()) {
            return Offer.TALK;
        }
        if (!isGroup(ranked.get(0).getKey())) {
            // The gate heard a request, the router talk or beyond her: today's "both must agree".
            return (ranked.get(0).getKey().equals(SkillCategory.BEYOND.name()) ? Offer.BEYOND : Offer.TALK).inDispute();
        }
        // The runner-up is the next group, whatever talk or beyond her scored in between.
        List<Map.Entry<String, Double>> groups = ranked.stream().filter(entry -> isGroup(entry.getKey())).toList();
        List<SkillGroup> chosen = new ArrayList<>(List.of(SkillGroup.valueOf(groups.get(0).getKey())));
        if (groups.get(0).getValue() < WIDEN_BELOW && groups.size() > 1) {
            chosen.add(SkillGroup.valueOf(groups.get(1).getKey()));
        }
        List<SkillId> offered = new ArrayList<>();
        for (SkillGroup group : chosen) {
            for (SkillId skill : group.skills()) {
                // A built skill must be one the server can run now; one not built yet is always
                // offered, so it is recognised. What the relationship does not allow is offered too,
                // and refused as what it is (Willingness).
                boolean runnable = !SkillId.implemented().contains(skill) || request.availableSkills().contains(skill);
                if (runnable) {
                    offered.add(skill);
                }
            }
        }
        return new Offer(offered, false, false);
    }

    /** Whether the router's best answer is a group; a router that fails reads as agreeing, as before. */
    private boolean routerHearsARequest(DecisionRequest request) {
        try {
            Map<String, Double> routes = route.probabilities(request.playerMessage(), ROUTES);
            return !routes.isEmpty() && isGroup(best(routes));
        } catch (Exception | LinkageError failure) {
            return false;
        }
    }

    private static boolean isGroup(String route) {
        for (SkillGroup group : SkillGroup.values()) {
            if (group.name().equals(route)) {
                return true;
            }
        }
        return false;
    }

    private static String best(Map<String, Double> probabilities) {
        return probabilities.entrySet().stream().max(Map.Entry.comparingByValue())
                .orElseThrow(() -> new IllegalStateException("no options")).getKey();
    }

    @Override
    public void close() {
        worker.shutdownNow();
        // A decision still running must finish before its sessions close under it, in native code.
        try {
            worker.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        for (Object stage : new Object[] {gate, route, skills}) {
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
