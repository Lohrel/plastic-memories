package dev.lohrel.plasticmemories.decision;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.TensorInfo;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One exported stage model: the player's words and the options go in as one sequence of a fixed
 * length, with a marker per option; one score per option comes out. Each stage was exported at its
 * own length and option count, which must match here.
 */
final class OptionModel implements OptionScorer, AutoCloseable {
    /** The question every stage was trained with. */
    static final String INSTRUCTIONS = "What is the player asking for?";

    private final OrtEnvironment environment;
    private final OrtSession session;
    private final DecisionTokenizer tokenizer;
    private final int length;
    private final int headLength;
    private final int slots;

    private OptionModel(OrtEnvironment environment, OrtSession session, DecisionTokenizer tokenizer,
                        int length, int headLength, int slots) {
        this.environment = environment;
        this.session = session;
        this.tokenizer = tokenizer;
        this.length = length;
        this.headLength = headLength;
        this.slots = slots;
    }

    static OptionModel open(Path model, DecisionTokenizer tokenizer, int length, int headLength, int slots)
            throws Exception {
        OrtEnvironment environment = OrtEnvironment.getEnvironment();
        OrtSession.SessionOptions options = new OrtSession.SessionOptions();
        // A few threads at most: each stage takes some milliseconds, and the game needs its cores.
        options.setIntraOpNumThreads(Math.min(4, Math.max(1, Runtime.getRuntime().availableProcessors() / 4)));
        OrtSession session = environment.createSession(model.toString(), options);
        try {
            requireShape(session, "input_ids", length, model);
            requireShape(session, "marker_pos", slots, model);
        } catch (IOException wrongShape) {
            session.close();
            throw wrongShape;
        }
        return new OptionModel(environment, session, tokenizer, length, headLength, slots);
    }

    /**
     * An older model left in the folder was exported at another size; run anyway, it would fail on
     * every message. Checked once, here, so it can be skipped instead.
     */
    static void requireShape(OrtSession session, String input, int expected, Path model) throws Exception {
        NodeInfo info = session.getInputInfo().get(input);
        if (info == null || !(info.getInfo() instanceof TensorInfo tensor) || tensor.getShape().length < 2) {
            throw new IOException(model.getFileName() + " has no " + input + " input");
        }
        long size = tensor.getShape()[1];
        // A dynamic size (-1) takes any length.
        if (size >= 0 && size != expected) {
            throw new IOException(model.getFileName() + " expects " + input + " of " + size + ", not " + expected
                    + ": it belongs to another version of the model");
        }
    }

    @Override
    public Map<String, Double> probabilities(String message, Map<String, String> options) throws Exception {
        if (options.size() > slots) {
            throw new IllegalArgumentException(options.size() + " options for a model with " + slots + " slots");
        }
        DecisionSequence sequence = DecisionSequenceBuilder.build(
                tokenizer, message, INSTRUCTIONS, options, length, headLength);
        long[][] ids = new long[1][length];
        long[][] attention = new long[1][length];
        long[][] markers = new long[1][slots];
        boolean[][] markerMask = new boolean[1][slots];
        Arrays.fill(ids[0], tokenizer.padToken());
        for (int index = 0; index < sequence.ids().length; index++) {
            ids[0][index] = sequence.ids()[index];
            attention[0][index] = 1;
        }
        for (int index = 0; index < sequence.markers().length && index < slots; index++) {
            markers[0][index] = sequence.markers()[index];
            markerMask[0][index] = true;
        }
        float[] logits;
        try (OnnxTensor idsTensor = OnnxTensor.createTensor(environment, ids);
             OnnxTensor attentionTensor = OnnxTensor.createTensor(environment, attention);
             OnnxTensor markerTensor = OnnxTensor.createTensor(environment, markers);
             OnnxTensor maskTensor = OnnxTensor.createTensor(environment, markerMask);
             OrtSession.Result result = session.run(Map.of(
                     "input_ids", idsTensor,
                     "attention_mask", attentionTensor,
                     "marker_pos", markerTensor,
                     "marker_mask", maskTensor))) {
            logits = ((float[][]) result.get(0).getValue())[0];
        }
        return softmax(List.copyOf(options.keySet()), logits);
    }

    private static Map<String, Double> softmax(List<String> names, float[] logits) {
        double max = Double.NEGATIVE_INFINITY;
        for (int index = 0; index < names.size(); index++) {
            max = Math.max(max, logits[index]);
        }
        double sum = 0;
        double[] exponentials = new double[names.size()];
        for (int index = 0; index < names.size(); index++) {
            exponentials[index] = Math.exp(logits[index] - max);
            sum += exponentials[index];
        }
        Map<String, Double> probabilities = new LinkedHashMap<>();
        for (int index = 0; index < names.size(); index++) {
            probabilities.put(names.get(index), exponentials[index] / sum);
        }
        return probabilities;
    }

    @Override
    public void close() {
        try {
            session.close();
        } catch (Exception ignored) {
            // Closing a session that already failed is not worth reporting.
        }
    }
}
