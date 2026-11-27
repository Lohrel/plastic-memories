package dev.lohrel.plasticmemories.skill;

/**
 * Cleans up what the model wrote. Since ADR 010 the model only writes dialogue, so this no longer
 * parses a protocol: it strips the labels a model might add out of habit, unwraps a line quoted
 * whole, and bounds the length. Gestures between asterisks are kept (ADR 024).
 */
public final class ModelReplyParser {
    public static final int MAX_DIALOGUE_LENGTH = 2_048;

    private ModelReplyParser() {
    }

    public static String dialogue(String modelOutput) {
        if (modelOutput == null || modelOutput.isBlank()) {
            return "...";
        }
        StringBuilder dialogue = new StringBuilder();
        for (String line : modelOutput.strip().lines().toList()) {
            String cleaned = unquote(stripLabel(line.strip()));
            if (cleaned.isBlank()) {
                continue;
            }
            if (!dialogue.isEmpty()) {
                dialogue.append('\n');
            }
            dialogue.append(cleaned);
        }
        String result = dialogue.toString().strip();
        if (result.isBlank()) {
            return "...";
        }
        return result.length() <= MAX_DIALOGUE_LENGTH ? result : result.substring(0, MAX_DIALOGUE_LENGTH);
    }

    /** The prompt's own notes (ADR 029's moment, the rules' reminder) copied back: hers to read, not to say. */
    private static final java.util.regex.Pattern NOTE =
            java.util.regex.Pattern.compile("^\\[(Day \\d+, \\d{2}:\\d{2}[^\\]]*|Now reply as [^\\]]*)\\]\\s*");

    /** Older prompts asked for "REPLY:" and "SKILL:" lines; models still produce them sometimes. */
    private static String stripLabel(String line) {
        line = NOTE.matcher(line).replaceFirst("");
        String lower = line.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("skill:")) {
            return "";
        }
        for (String label : new String[] {"reply:", "dialogue:", "response:"}) {
            if (lower.startsWith(label)) {
                return line.substring(label.length()).strip();
            }
        }
        return line;
    }

    /**
     * A whole line wrapped in quotes is the model quoting itself, not the character speaking. A line
     * with quotes inside it is left alone: "Hello," she said, "come in." is dialogue, not a quotation.
     */
    private static String unquote(String line) {
        boolean wrapped = line.length() > 1 && line.startsWith("\"") && line.endsWith("\"")
                && line.indexOf('"', 1) == line.length() - 1;
        return wrapped ? line.substring(1, line.length() - 1).strip() : line;
    }
}
