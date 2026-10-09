package dev.lohrel.plasticmemories.skill;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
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
     * "Carrot on a Stick"): no reason to choose an item. One-letter words neither, nor numbers: "13
     * diamonds" is a count, not "music disc 13".
     */
    private static final Set<String> FILLER = Set.of("of", "the", "and", "on", "an", "with", "for", "in", "de", "da",
            "do", "das", "dos", "com", "em", "no", "na", "para", "del", "los", "las", "con", "des", "du", "la", "le",
            "et", "sur", "avec", "von", "der", "die", "und", "mit", "auf");

    /**
     * An item and its names (the game's language first, then English), each name's words worked out once:
     * a list of every item in the game is matched against each message.
     *
     * @param count how many there are, which settles a tie ("iron": the ingots, not the one pickaxe)
     */
    public static final class Candidate {
        private final String itemId;
        private final List<String> names;
        private final int count;
        private final List<Name> prepared;

        public Candidate(String itemId, List<String> names, int count) {
            this.itemId = itemId;
            this.names = List.copyOf(names);
            this.count = count;
            this.prepared = this.names.stream().map(Name::of).filter(name -> !name.words().isEmpty()).toList();
        }

        public String itemId() {
            return itemId;
        }

        public List<String> names() {
            return names;
        }

        public int count() {
            return count;
        }

        /** The same item and names, with how many she has of it. */
        public Candidate withCount(int count) {
            return new Candidate(itemId, names, count);
        }
    }

    /** One name, normalized: its words that say something, and the whole of it for names written without spaces. */
    private record Name(List<String> words, String joined, boolean ideographic) {
        static Name of(String name) {
            String normalised = normalise(name);
            List<String> words = ItemAsked.words(normalised).stream()
                    .filter(word -> !FILLER.contains(word) && word.codePointCount(0, word.length()) > 1
                            && !word.chars().allMatch(Character::isDigit))
                    .toList();
            return new Name(words, normalised.replace(" ", ""), normalised.codePoints().anyMatch(Character::isIdeographic));
        }
    }

    /**
     * How a candidate's best name matched a message: the name's words that were said, all of its words,
     * and whether every one was said.
     */
    public record Match(String itemId, Set<String> said, Set<String> words, boolean complete, int count) {
    }

    private ItemAsked() {
    }

    public static Optional<String> in(String message, List<Candidate> candidates) {
        return matches(message, candidates).stream()
                .max(Comparator.comparingInt((Match match) -> match.said().size())
                        .thenComparing(Match::complete)
                        .thenComparingInt(Match::count))
                .map(Match::itemId);
    }

    /** Every candidate one of whose names was said, at least in part: its best name's match. */
    public static List<Match> matches(String message, List<Candidate> candidates) {
        String text = normalise(message);
        List<String> spoken = words(text);
        String joined = text.replace(" ", "");
        return candidates.stream()
                .map(candidate -> best(candidate, spoken, joined))
                .flatMap(Optional::stream)
                .toList();
    }

    /** The name that matched most, a complete one preferred among equals. */
    private static Optional<Match> best(Candidate candidate, List<String> spoken, String joined) {
        Match best = null;
        for (Name name : candidate.prepared) {
            Set<String> said = new LinkedHashSet<>();
            if (name.ideographic()) {
                // No spaces between words: the whole name appears in the sentence, or it does not.
                if (joined.contains(name.joined())) {
                    said.addAll(name.words());
                }
            } else {
                for (String word : name.words()) {
                    if (spoken.stream().anyMatch(heard -> same(word, heard))) {
                        said.add(word);
                    }
                }
            }
            if (said.isEmpty()) {
                continue;
            }
            Set<String> words = new LinkedHashSet<>(name.words());
            boolean complete = said.size() == words.size();
            if (best == null || said.size() > best.said().size() || said.size() == best.said().size() && complete
                    && !best.complete()) {
                best = new Match(candidate.itemId(), Set.copyOf(said), Set.copyOf(words), complete, candidate.count());
            }
        }
        return Optional.ofNullable(best);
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
