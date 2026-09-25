package dev.lohrel.plasticmemories.skill;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Which of the items she knows of the player asked for (ADR 025): chosen only among what is there, so
 * she never sets off for something that does not exist. By the item's names, in the game's language
 * and in English, until the skills model answers "which item?" (trained with v15).
 */
public final class ItemAsked {
    /**
     * Words that are part of a name but say nothing on their own ("Barra de Ferro", "Book and Quill",
     * "Carrot on a Stick"): no reason to choose an item. One-letter words neither.
     */
    private static final Set<String> FILLER = Set.of("of", "the", "and", "on", "an", "with", "for", "in", "de", "da",
            "do", "das", "dos", "com", "em", "no", "na", "para", "del", "los", "las", "con", "des", "du", "la", "le",
            "et", "sur", "avec", "von", "der", "die", "und", "mit", "auf");

    /**
     * @param names what the item is called: the game's language first, then English
     * @param count how many there are, which settles a tie ("iron": the ingots, not the one pickaxe)
     */
    public record Candidate(String itemId, List<String> names, int count) {
    }

    private ItemAsked() {
    }

    public static Optional<String> in(String message, List<Candidate> candidates) {
        String text = normalise(message);
        List<String> words = words(text);
        String joined = text.replace(" ", "");
        return candidates.stream()
                .map(candidate -> new Scored(candidate, score(candidate, words, joined)))
                .filter(scored -> scored.matched() > 0)
                .max(Comparator.comparingInt(Scored::matched)
                        .thenComparing(Scored::complete)
                        .thenComparingInt(scored -> scored.candidate().count()))
                .map(scored -> scored.candidate().itemId());
    }

    private record Scored(Candidate candidate, int matched, boolean complete) {
        Scored(Candidate candidate, int[] score) {
            this(candidate, score[0], score[1] == 1);
        }
    }

    /** How many of a name's words the player said (the best of its names), and whether all of them. */
    private static int[] score(Candidate candidate, List<String> said, String saidJoined) {
        int best = 0;
        boolean complete = false;
        for (String name : candidate.names()) {
            String normalised = normalise(name);
            List<String> nameWords = words(normalised).stream()
                    .filter(word -> !FILLER.contains(word) && word.codePointCount(0, word.length()) > 1)
                    .toList();
            if (nameWords.isEmpty()) {
                continue;
            }
            int matched;
            boolean all;
            if (normalised.codePoints().anyMatch(Character::isIdeographic)) {
                // No spaces between words: the whole name appears in the sentence, or it does not.
                all = saidJoined.contains(normalised.replace(" ", ""));
                matched = all ? nameWords.size() : 0;
            } else {
                matched = (int) nameWords.stream().filter(word -> said.stream().anyMatch(spoken -> same(word, spoken))).count();
                all = matched == nameWords.size();
            }
            if (matched > best || matched == best && all && !complete) {
                best = matched;
                complete = all;
            }
        }
        return new int[] {best, complete ? 1 : 0};
    }

    /** The same word, or its plural: "apple"/"apples", "maca"/"macas", "tocha"/"tochas". */
    private static boolean same(String name, String spoken) {
        if (name.equals(spoken)) {
            return true;
        }
        String longer = name.length() > spoken.length() ? name : spoken;
        String shorter = longer == name ? spoken : name;
        return shorter.length() >= 3 && longer.startsWith(shorter) && longer.length() - shorter.length() <= 2
                && longer.substring(shorter.length()).matches("e?s");
    }

    private static List<String> words(String text) {
        return Arrays.stream(text.split("[^\\p{L}\\p{N}]+")).filter(word -> !word.isEmpty()).toList();
    }

    private static String normalise(String text) {
        String decomposed = Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return Normalizer.normalize(decomposed.replaceAll("(?<=\\p{IsLatin})\\p{M}+", ""), Normalizer.Form.NFC);
    }
}
