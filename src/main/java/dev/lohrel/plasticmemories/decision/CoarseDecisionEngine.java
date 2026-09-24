package dev.lohrel.plasticmemories.decision;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Decides what kind of thing was asked for, then hands the question to the skill engine with only
 * that kind's skills on the table.
 *
 * <p>Two small models beat one bigger list: measured on real chat lines, this reads 0.93 against
 * 0.85 for offering every skill at once, and the gain is in both directions — it acts on more real
 * requests and interrupts far fewer conversations. It costs about 44 MB and 20 ms, and shares the
 * tokenizer with the skill model, which is the expensive part.
 */
public final class CoarseDecisionEngine implements DecisionEngine, AutoCloseable {
    /**
     * The exported first stage is narrower than the skill model: four options, less text. The head
     * is the question and the four descriptions, which need about 115 tokens whole.
     */
    static final int SEQUENCE_LENGTH = 224;
    static final int HEAD_LENGTH = 128;
    static final int OPTION_SLOTS = 4;
    /** The question the model was trained with, the same one the skill model answers. */
    private static final String INSTRUCTIONS = "What is the player asking for?";

    private final OrtEnvironment environment;
    private final OrtSession session;
    private final DecisionTokenizer tokenizer;
    private final DecisionEngine skills;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "plastic-memories-categories");
        thread.setDaemon(true);
        return thread;
    });

    private CoarseDecisionEngine(OrtEnvironment environment, OrtSession session,
                                 DecisionTokenizer tokenizer, DecisionEngine skills) {
        this.environment = environment;
        this.session = session;
        this.tokenizer = tokenizer;
        this.skills = skills;
    }

    static CoarseDecisionEngine open(Path model, DecisionTokenizer tokenizer, DecisionEngine skills)
            throws Exception {
        OrtEnvironment environment = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
        options.setIntraOpNumThreads(Math.min(4, Math.max(1, Runtime.getRuntime().availableProcessors() / 4)));
        return new CoarseDecisionEngine(environment, environment.createSession(model.toString(), options),
                tokenizer, skills);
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
            return read(message);
        } catch (Exception | LinkageError failure) {
            return null;
        }
    }

    private CompletableFuture<DecisionResult> narrowAndDecide(DecisionRequest request, SkillCategory category) {
        List<SkillId> narrowed = category.narrow(request.availableSkills());
        if (category == SkillCategory.TALKING || narrowed.isEmpty()) {
            // Nothing was asked for, so nothing is offered: the skill engine still answers, and
            // with no skills on the table it can only say so.
            return skills.decide(new DecisionRequest(request.state(), request.playerMessage(), List.of()));
        }
        return skills.decide(new DecisionRequest(request.state(), request.playerMessage(), narrowed));
    }

    private SkillCategory read(String message) throws Exception {
        Map<String, String> criteria = SkillCategory.criteria();
        DecisionSequence sequence = DecisionSequenceBuilder.build(
                tokenizer, message, INSTRUCTIONS, criteria, SEQUENCE_LENGTH, HEAD_LENGTH);

        long[][] ids = new long[1][SEQUENCE_LENGTH];
        long[][] attention = new long[1][SEQUENCE_LENGTH];
        long[][] markers = new long[1][OPTION_SLOTS];
        boolean[][] markerMask = new boolean[1][OPTION_SLOTS];
        Arrays.fill(ids[0], tokenizer.padToken());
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
            float[] logits = ((float[][]) result.get(0).getValue())[0];
            SkillCategory[] categories = SkillCategory.values();
            int best = 0;
            for (int index = 1; index < categories.length; index++) {
                if (logits[index] > logits[best]) {
                    best = index;
                }
            }
            return categories[best];
        }
    }

    @Override
    public void close() {
        worker.shutdownNow();
        try {
            session.close();
        } catch (Exception ignored) {
            // Closing a session that already failed is not worth reporting.
        }
        if (skills instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception ignored) {
                // Same.
            }
        }
    }
}
