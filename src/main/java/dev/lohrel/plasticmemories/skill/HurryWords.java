package dev.lohrel.plasticmemories.skill;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Whether the player's line told her to hurry (ADR 033 §1): a fixed English list, read on the client
 * from the line that asked for the task. "No rush" and "don't run" are not hurrying: a hurry word with
 * a "no", "not" or "don't" just before it does not count. Nor is "a quick bath": "quick" before a thing
 * describes the thing. Time words ("right now", "now!", "fast") are not on the list: play, 2026-11-30,
 * "I'm going to take a bath right now" was the player's own bath, and she ran.
 */
public final class HurryWords {
    private static final Pattern HURRY = Pattern.compile("\\b(hurry|quick|quickly|asap|run|rush)\\b");
    /** "A quick bath", "a quick look": quick between an article and a thing describes the thing, not her pace. */
    private static final Pattern ARTICLE_BEFORE = Pattern.compile("\\b(a|an|the|my|your|some|one)\\s+$");
    private static final Pattern THING_AFTER = Pattern.compile("\\s+[a-z]+");
    /** Up to three words before the hurry word, ending with a negation. */
    private static final Pattern NEGATED = Pattern.compile(
            "\\b(no|not|don't|dont|do not|never|without)\\b(\\s+[a-z']+){0,2}\\s*$");

    private HurryWords() {
    }

    public static boolean in(String line) {
        String text = line.toLowerCase(Locale.ROOT).replace('’', '\'');
        Matcher hurry = HURRY.matcher(text);
        while (hurry.find()) {
            boolean quickThing = hurry.group(1).equals("quick")
                    && ARTICLE_BEFORE.matcher(text.substring(0, hurry.start())).find()
                    && THING_AFTER.matcher(text.substring(hurry.end())).lookingAt();
            if (!quickThing && !NEGATED.matcher(text.substring(0, hurry.start())).find()) {
                return true;
            }
        }
        return false;
    }
}
