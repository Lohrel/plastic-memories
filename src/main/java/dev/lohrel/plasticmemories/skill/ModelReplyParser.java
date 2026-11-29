package dev.lohrel.plasticmemories.skill;

import dev.lohrel.plasticmemories.npc.ReplyGesture;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Cleans up what the model wrote. Since ADR 010 the model only writes dialogue, so this no longer
 * parses a protocol: it strips the labels a model might add out of habit, unwraps a line quoted
 * whole, and bounds the length. Since ADR 031 it also takes out the one gesture tag her words may
 * end with ({@code {nod}}); the words themselves are left as she wrote them.
 */
public final class ModelReplyParser {
    public static final int MAX_DIALOGUE_LENGTH = 2_048;

    /**
     * A tag's shape at the end of her words, stray end punctuation included ("Sure. {nod}."), or at the
     * start; several in a row come off one by one. A tag off the list comes off all the same.
     */
    private static final Pattern TAG_AT_END = Pattern.compile("\\s*\\{([A-Za-z _-]{1,24})\\}[.!?]*\\s*$");
    private static final Pattern TAG_AT_START = Pattern.compile("^\\s*\\{([A-Za-z _-]{1,24})\\}\\s*");

    /**
     * Her words; the tags she wrote, as written, kept for the recording (ADR 031); and the gesture she
     * makes: the first action on the list, else the first gesture.
     */
    public record Reply(String dialogue, List<String> tags, Optional<ReplyGesture> gesture) {
    }

    private ModelReplyParser() {
    }

    public static String dialogue(String modelOutput) {
        return parse(modelOutput).dialogue();
    }

    public static Reply parse(String modelOutput) {
        String cleaned = clean(modelOutput);
        List<String> leading = new ArrayList<>();
        List<String> trailing = new ArrayList<>();
        Matcher start;
        while ((start = TAG_AT_START.matcher(cleaned)).find()) {
            leading.add(start.group(1).strip());
            cleaned = cleaned.substring(start.end());
        }
        Matcher end;
        while ((end = TAG_AT_END.matcher(cleaned)).find()) {
            trailing.add(0, end.group(1).strip());
            cleaned = cleaned.substring(0, end.start());
        }
        List<String> tags = new ArrayList<>(leading);
        tags.addAll(trailing);
        // An action she names is meant (a hug), so it wins over a plain gesture written beside it (a nod).
        List<ReplyGesture> named = tags.stream().map(ReplyGesture::fromTag).flatMap(Optional::stream).toList();
        Optional<ReplyGesture> gesture = named.stream().filter(tag -> tag.action().isPresent()).findFirst()
                .or(() -> named.stream().findFirst());
        // "Fine." {nod}: the quotes were around the words, which the tag hid from the line check.
        cleaned = tags.isEmpty() ? cleaned : unquote(cleaned.strip());
        if (cleaned.isBlank()) {
            return new Reply("...", List.copyOf(tags), gesture);
        }
        return new Reply(cleaned.length() <= MAX_DIALOGUE_LENGTH ? cleaned : cleaned.substring(0, MAX_DIALOGUE_LENGTH),
                List.copyOf(tags), gesture);
    }

    /** The labels, notes and whole-line quotes taken off, line by line; empty if nothing is left. */
    private static String clean(String modelOutput) {
        if (modelOutput == null || modelOutput.isBlank()) {
            return "";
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
        return dialogue.toString().strip();
    }

    /** The prompt's own notes (ADR 029's moment, the rules' reminder) copied back: hers to read, not to say. */
    private static final java.util.regex.Pattern NOTE =
            java.util.regex.Pattern.compile("^\\[(Day \\d+, \\d{2}:\\d{2}[^\\]]*|Now reply as .*)\\]\\s*");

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
