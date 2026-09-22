package dev.lohrel.plasticmemories.decision;

/**
 * The tokenizer the decision model was trained with. Kept as an interface so the sequence builder
 * can be tested without the 34 MB vocabulary file or a native library.
 */
public interface DecisionTokenizer {
    /** Token ids for this text, with no special tokens added. */
    int[] encode(String text);

    int clsToken();

    int sepToken();

    int maskToken();

    int padToken();
}
