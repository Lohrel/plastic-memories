package dev.lohrel.plasticmemories.skill;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whether the player's line told her to hurry (ADR 033 §1): a fixed English list, read on the client
 * from the line that asked for the task. "No rush" and "don't run" are not hurrying: a hurry word with
 * a "no", "not" or "don't" just before it does not count.
 */
public final class HurryWords {
    private static final Pattern HURRY = Pattern.compile(
            "\\b(hurry|quick|quickly|fast|asap|right now|run|rush)\\b|\\bnow!");
    /** Up to three words before the hurry word, ending with a negation. */
    private static final Pattern NEGATED = Pattern.compile(
            "\\b(no|not|don't|dont|do not|never|without)\\b(\\s+[a-z']+){0,2}\\s*$");

    private HurryWords() {
    }

    public static boolean in(String line) {
        String text = line.toLowerCase(Locale.ROOT).replace('’', '\'');
        Matcher hurry = HURRY.matcher(text);
        while (hurry.find()) {
            if (!NEGATED.matcher(text.substring(0, hurry.start())).find()) {
                return true;
            }
        }
        return false;
    }
}
