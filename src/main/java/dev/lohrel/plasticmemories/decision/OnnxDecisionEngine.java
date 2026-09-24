package dev.lohrel.plasticmemories.decision;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.concurrent.TimeUnit;

/**
 * Reads the player's message with the downloaded model (ADR 010) to work out which skill is being
 * asked for, in any language. Whether the NPC agrees stays with the rules engine, which knows what
 * the NPC's state means; the model only does the language part.
 *
 * <p>Inference takes about 20 ms and runs on its own thread, never the render thread.
 */
public final class OnnxDecisionEngine implements DecisionEngine, AutoCloseable {
    /** The exported model has fixed input shapes, so every input is padded to these. */
    private static final Logger LOGGER = LoggerFactory.getLogger(OnnxDecisionEngine.class);
    private static final int SEQUENCE_LENGTH = DecisionSequenceBuilder.MAX_LENGTH;
    private static final int OPTION_SLOTS = 16;
    /** The router was exported longer than the skill model: fourteen descriptions make a long head. */
    private static final int ROUTE_LENGTH = 352;
    private static final int ROUTE_HEAD_LENGTH = 272;
    /** The question the model was trained with. Changing it means retraining. */
    private static final String INSTRUCTIONS = "What is the player asking for?";
    /**
     * When the model acts. It answers over every option it was offered, so a bare margin shrinks as
     * skills are added: the reading also has to be the likeliest one outright. Roleplay narration is
     * what lands in the gap, reading as a request at four tenths with the rest of the field behind.
     */
    private static final double MINIMUM_PROBABILITY = 0.5;
    private static final double MINIMUM_MARGIN = 0.15;

    private final OrtEnvironment environment;
    private final OrtSession session;
    private final DecisionTokenizer tokenizer;
    private final DecisionEngine complianceEngine;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "plastic-memories-decisions");
        thread.setDaemon(true);
        return thread;
    });

    private OnnxDecisionEngine(OrtEnvironment environment, OrtSession session,
                               DecisionTokenizer tokenizer, DecisionEngine complianceEngine) {
        this.environment = environment;
        this.session = session;
        this.tokenizer = tokenizer;
        this.complianceEngine = Objects.requireNonNull(complianceEngine, "complianceEngine");
    }

    /** Loads the model, or throws if it is missing or unreadable; callers fall back to the rules engine. */
    public static DecisionEngine open(DecisionModelFiles files, DecisionEngine complianceEngine)
            throws Exception {
        if (!files.installed()) {
            throw new IOException("The decision model is not installed.");
        }
        DecisionNativeLibraries natives = files.natives();
        // Only when they are there: an override pointing at nothing would stop the libraries from
        // falling back to binaries they carry themselves, which is how the tests run them.
        if (natives.installed()) {
            natives.apply();
        }
        DecisionTokenizer tokenizer = new HuggingFaceDecisionTokenizer(files.tokenizer());
        OnnxDecisionEngine skills;
        try {
            skills = open(files.model(), tokenizer, complianceEngine);
        } catch (Exception | LinkageError failure) {
            closeQuietly(tokenizer);
            throw failure;
        }
        if (!files.hasCoarse()) {
            return skills;
        }
        // The models share the tokenizer, which is most of the memory any of them costs. A stage that
        // will not open is left out, not the whole model: the skill model still answers.
        OptionModel gate = openStage(files.coarse(), tokenizer, CoarseDecisionEngine.SEQUENCE_LENGTH,
                CoarseDecisionEngine.HEAD_LENGTH, CoarseDecisionEngine.OPTION_SLOTS);
        if (gate == null) {
            return skills;
        }
        if (files.hasRoute()) {
            OptionModel route = openStage(files.route(), tokenizer, ROUTE_LENGTH, ROUTE_HEAD_LENGTH, OPTION_SLOTS);
            if (route != null) {
                return new HybridDecisionEngine(gate, route, skills);
            }
        }
        return new CoarseDecisionEngine(gate, skills);
    }

    /** A stage of the cascade, or null (logged once) if it will not open or is from another version. */
    private static OptionModel openStage(Path model, DecisionTokenizer tokenizer, int length, int head, int slots) {
        try {
            return OptionModel.open(model, tokenizer, length, head, slots);
        } catch (Exception | LinkageError failure) {
            LOGGER.warn("Plastic Memories: {} left out of the decision cascade: {}", model.getFileName(),
                    failure.getMessage());
            return null;
        }
    }

    private static void closeQuietly(DecisionTokenizer tokenizer) {
        if (tokenizer instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception ignored) {
                // Nothing more to do with a tokenizer that would not load a model beside it.
            }
        }
    }

    static OnnxDecisionEngine open(Path model, DecisionTokenizer tokenizer, DecisionEngine complianceEngine)
            throws Exception {
        OrtEnvironment environment = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
        // Two threads is plenty for a 20 ms model and leaves the game its cores.
        options.setIntraOpNumThreads(Math.min(4, Math.max(1, Runtime.getRuntime().availableProcessors() / 4)));
        OrtSession session = environment.createSession(model.toString(), options);
        try {
            OptionModel.requireShape(session, "input_ids", SEQUENCE_LENGTH, model);
            OptionModel.requireShape(session, "marker_pos", OPTION_SLOTS, model);
        } catch (Exception wrongShape) {
            session.close();
            throw wrongShape;
        }
        return new OnnxDecisionEngine(environment, session, tokenizer, complianceEngine);
    }

    @Override
    public String describe() {
        return "the model";
    }

    @Override
    public CompletableFuture<DecisionResult> decide(DecisionRequest request) {
        return CompletableFuture
                .supplyAsync(() -> intent(request), worker)
                .thenCombine(complianceEngine.decide(request), OnnxDecisionEngine::combine)
                // A broken or missing model must never cost the player their reply: fall back to
                // the rules engine, which answers everything.
                .exceptionallyCompose(failure -> complianceEngine.decide(request));
    }

    /**
     * The model answers what was asked for; the rules engine answers whether the NPC agrees and in
     * what tone, because those follow from state the model was never trained on.
     */
    private static DecisionResult combine(DecisionAnswer<SkillId> intent, DecisionResult rules) {
        Compliance compliance = intent.choice() == SkillId.NONE
                ? Compliance.OBEY
                : rules.compliance().choice();
        return new DecisionResult(
                new DecisionAnswer<>(compliance, rules.compliance().probabilities(), rules.compliance().confidence()),
                intent,
                rules.tone());
    }

    private DecisionAnswer<SkillId> intent(DecisionRequest request) {
        List<SkillId> options = request.availableSkills().stream()
                .filter(skill -> skill != SkillId.NONE)
                // A skill the NPC would never entertain from this player is not offered at all.
                .filter(skill -> skill.allowedAt(request.state().relationship()))
                .limit(OPTION_SLOTS - 1L)
                .toList();
        LinkedHashMap<String, String> criteria = new LinkedHashMap<>();
        for (SkillId skill : options) {
            criteria.put(skill.name(), skill.description());
        }
        criteria.put(SkillId.NONE.name(), SkillId.NONE.description());

        DecisionSequence sequence = DecisionSequenceBuilder.build(
                tokenizer, request.playerMessage(), INSTRUCTIONS, criteria);
        float[] logits = run(sequence, criteria.size());

        List<SkillId> ordered = new java.util.ArrayList<>(options);
        ordered.add(SkillId.NONE);
        DecisionAnswer<SkillId> answer = answer(ordered, logits);
        return DecisionEngine.onlyIfSure(answer,
                answer.probabilityOf(answer.choice()) >= MINIMUM_PROBABILITY
                        && answer.confidence() >= MINIMUM_MARGIN);
    }

    private float[] run(DecisionSequence sequence, int optionCount) {
        long[][] ids = new long[1][SEQUENCE_LENGTH];
        long[][] attention = new long[1][SEQUENCE_LENGTH];
        long[][] markers = new long[1][OPTION_SLOTS];
        boolean[][] markerMask = new boolean[1][OPTION_SLOTS];
        java.util.Arrays.fill(ids[0], tokenizer.padToken());
        for (int index = 0; index < sequence.ids().length; index++) {
            ids[0][index] = sequence.ids()[index];
            attention[0][index] = 1;
        }
        for (int index = 0; index < sequence.markers().length && index < OPTION_SLOTS; index++) {
            markers[0][index] = sequence.markers()[index];
            markerMask[0][index] = true;
        }

        try (OnnxTensor idsTensor = OnnxTensor.createTensor(environment, ids);
             OnnxTensor attentionTensor = OnnxTensor.createTensor(environment, attention);
             OnnxTensor markerTensor = OnnxTensor.createTensor(environment, markers);
             OnnxTensor maskTensor = OnnxTensor.createTensor(environment, markerMask);
             OrtSession.Result result = session.run(Map.of(
                     "input_ids", idsTensor,
                     "attention_mask", attentionTensor,
                     "marker_pos", markerTensor,
                     "marker_mask", maskTensor))) {
            float[][] output = (float[][]) result.get(0).getValue();
            return java.util.Arrays.copyOf(output[0], optionCount);
        } catch (Exception exception) {
            throw new IllegalStateException("The decision model could not be run.", exception);
        }
    }

    /** Softmax over the option logits, with the margin as confidence, like the built-in engine. */
    private static DecisionAnswer<SkillId> answer(List<SkillId> options, float[] logits) {
        double highest = Double.NEGATIVE_INFINITY;
        for (float logit : logits) {
            highest = Math.max(highest, logit);
        }
        double total = 0;
        double[] exponentials = new double[logits.length];
        for (int index = 0; index < logits.length; index++) {
            exponentials[index] = Math.exp(logits[index] - highest);
            total += exponentials[index];
        }
        LinkedHashMap<SkillId, Double> probabilities = new LinkedHashMap<>();
        SkillId best = options.getFirst();
        // Both start below any probability, so a single option ends up certain rather than at 2.0.
        double bestValue = -1;
        double runnerUp = -1;
        for (int index = 0; index < options.size(); index++) {
            double probability = exponentials[index] / total;
            probabilities.put(options.get(index), probability);
            if (probability > bestValue) {
                runnerUp = bestValue;
                best = options.get(index);
                bestValue = probability;
            } else if (probability > runnerUp) {
                runnerUp = probability;
            }
        }
        return new DecisionAnswer<>(best, probabilities, Math.min(1, Math.max(0, bestValue - Math.max(0, runnerUp))));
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
        try {
            session.close();
        } catch (Exception ignored) {
            // Closing a session that already failed is not worth reporting.
        }
        if (tokenizer instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception ignored) {
                // Same.
            }
        }
    }
}
