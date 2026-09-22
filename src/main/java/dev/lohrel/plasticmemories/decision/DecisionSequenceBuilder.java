package dev.lohrel.plasticmemories.decision;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Builds the model's input: {@code [CLS] question [SEP] [MASK] option0 [MASK] option1 ... [SEP]
 * text [SEP]}, with one mask marker per option.
 *
 * <p>This is a port of the layout the model was trained with, so it must stay exactly in step with
 * it: the golden vectors in the tests compare it token for token against the Python original.
 */
public final class DecisionSequenceBuilder {
    /** The whole input, matching the exported model's fixed input shape. */
    public static final int MAX_LENGTH = 192;
    /** The question and its options may not take more than this, so the player's text always fits. */
    public static final int HEAD_MAX_LENGTH = 110;
    /** Each option's text is cut to this, as in training. */
    private static final int MAX_OPTION_TOKENS = 48;
    private static final int MIN_OPTION_BUDGET = 16;
    private static final int MIN_QUESTION_TOKENS = 8;

    private DecisionSequenceBuilder() {
    }

    public static DecisionSequence build(
            DecisionTokenizer tokenizer, String text, String instructions, Map<String, String> options) {
        List<int[]> optionIds = new ArrayList<>(options.size());
        for (Map.Entry<String, String> option : options.entrySet()) {
            int[] encoded = tokenizer.encode(" " + option.getKey() + ": " + option.getValue());
            optionIds.add(prefixWithMarker(tokenizer.maskToken(), encoded, MAX_OPTION_TOKENS));
        }

        int optionBudget = HEAD_MAX_LENGTH - totalLength(optionIds);
        if (optionBudget < MIN_OPTION_BUDGET) {
            // Too many options to fit: give each an equal share instead of dropping the last ones.
            int each = Math.max(4, (HEAD_MAX_LENGTH - MIN_OPTION_BUDGET) / Math.max(1, optionIds.size()));
            for (int index = 0; index < optionIds.size(); index++) {
                optionIds.set(index, truncate(optionIds.get(index), each));
            }
            optionBudget = HEAD_MAX_LENGTH - totalLength(optionIds);
        }

        int[] question = truncate(tokenizer.encode("choice question: " + instructions),
                Math.max(MIN_QUESTION_TOKENS, optionBudget));

        ArrayList<Integer> ids = new ArrayList<>(MAX_LENGTH);
        ids.add(tokenizer.clsToken());
        for (int id : question) {
            ids.add(id);
        }
        ids.add(tokenizer.sepToken());

        int[] markers = new int[optionIds.size()];
        for (int index = 0; index < optionIds.size(); index++) {
            markers[index] = ids.size();
            for (int id : optionIds.get(index)) {
                ids.add(id);
            }
        }
        ids.add(tokenizer.sepToken());

        int room = Math.max(0, MAX_LENGTH - ids.size() - 1);
        for (int id : truncate(tokenizer.encode(text), room)) {
            ids.add(id);
        }
        ids.add(tokenizer.sepToken());

        int[] result = new int[Math.min(ids.size(), MAX_LENGTH)];
        for (int index = 0; index < result.length; index++) {
            result[index] = ids.get(index);
        }
        return new DecisionSequence(result, keepMarkersInRange(markers, result.length));
    }

    private static int[] prefixWithMarker(int marker, int[] encoded, int limit) {
        int[] cut = truncate(encoded, limit);
        int[] withMarker = new int[cut.length + 1];
        withMarker[0] = marker;
        System.arraycopy(cut, 0, withMarker, 1, cut.length);
        return withMarker;
    }

    private static int[] truncate(int[] ids, int limit) {
        return ids.length <= limit ? ids : java.util.Arrays.copyOf(ids, Math.max(0, limit));
    }

    private static int totalLength(List<int[]> ids) {
        int total = 0;
        for (int[] item : ids) {
            total += item.length;
        }
        return total;
    }

    /** An option whose marker fell outside the input can never be chosen, so it is dropped. */
    private static int[] keepMarkersInRange(int[] markers, int length) {
        int kept = 0;
        for (int marker : markers) {
            if (marker < length) {
                kept++;
            }
        }
        int[] result = new int[kept];
        int index = 0;
        for (int marker : markers) {
            if (marker < length) {
                result[index++] = marker;
            }
        }
        return result;
    }
}
