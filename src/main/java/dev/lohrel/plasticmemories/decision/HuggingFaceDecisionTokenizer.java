package dev.lohrel.plasticmemories.decision;

import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;
import java.io.IOException;
import java.nio.file.Path;

/** The trained tokenizer, read from the downloaded {@code tokenizer.json}. */
public final class HuggingFaceDecisionTokenizer implements DecisionTokenizer, AutoCloseable {
    private final HuggingFaceTokenizer tokenizer;
    private final int cls;
    private final int sep;
    private final int mask;
    private final int pad;

    public HuggingFaceDecisionTokenizer(Path tokenizerJson) throws IOException {
        this.tokenizer = load(tokenizerJson);
        // Looked up rather than hardcoded, so a retrained model with a different vocabulary works.
        this.cls = special("start", "<bos>", "<s>", "[CLS]", "<cls>");
        this.sep = special("separator", "<eos>", "</s>", "[SEP]", "<sep>");
        this.mask = special("mask", "<mask>", "[MASK]");
        this.pad = special("padding", "<pad>", "[PAD]");
    }

    /**
     * The tokenizer reads the file naming its binary through the thread's context classloader, and
     * the thread that opens the model in game knows nothing about the mod's libraries: without this
     * it fails with an AssertionError before the model is ever touched. Its own loader always knows.
     */
    private static HuggingFaceTokenizer load(Path tokenizerJson) throws IOException {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        thread.setContextClassLoader(HuggingFaceTokenizer.class.getClassLoader());
        try {
            return HuggingFaceTokenizer.newInstance(tokenizerJson);
        } finally {
            thread.setContextClassLoader(previous);
        }
    }

    /**
     * Finds a special token by trying the names different vocabularies use for it. mmBERT calls
     * them {@code <bos>} and {@code <eos>}; guessing {@code <s>} instead silently encodes the text
     * "&lt;s&gt;" as ordinary words and quietly changes every answer.
     */
    private int special(String role, String... candidates) {
        for (String candidate : candidates) {
            long[] ids = tokenizer.encode(candidate, false, false).getIds();
            if (ids.length == 1) {
                return (int) ids[0];
            }
        }
        throw new IllegalStateException("This tokenizer has no " + role + " token: tried "
                + String.join(", ", candidates));
    }

    @Override
    public int[] encode(String text) {
        long[] ids = tokenizer.encode(text, false, false).getIds();
        int[] result = new int[ids.length];
        for (int index = 0; index < ids.length; index++) {
            result[index] = (int) ids[index];
        }
        return result;
    }

    @Override
    public int clsToken() {
        return cls;
    }

    @Override
    public int sepToken() {
        return sep;
    }

    @Override
    public int maskToken() {
        return mask;
    }

    @Override
    public int padToken() {
        return pad;
    }

    @Override
    public void close() {
        tokenizer.close();
    }
}
