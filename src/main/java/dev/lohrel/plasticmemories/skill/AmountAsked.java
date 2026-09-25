package dev.lohrel.plasticmemories.skill;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * How many of a thing the player asked for (ADR 025), read by rule, not by the decision model: digits,
 * number words up to twenty in the eight languages, a dozen, a stack, all of it. With no number, one
 * tool, weapon or piece of armour, four of anything else. Articles ("a", "uma", "une") are no count.
 */
public final class AmountAsked {
    /** Nine stacks: more than she carries; she brings what there is and what she can. */
    public static final int MAX = 64 * 9;
    /** "All of it": as many as there are and she can carry. */
    public static final int ALL = MAX;
    public static final int STACK = 64;

    private static final Map<String, Integer> WORDS = new HashMap<>();
    private static final Set<String> DOZEN = Set.of("dozen", "dozens", "duzia", "duzias", "docena", "docenas",
            "douzaine", "douzaines", "dutzend", "дюжина", "дюжину", "дюжины");
    private static final Set<String> STACKS = Set.of("stack", "stacks", "pilha", "pilhas", "pack", "packs",
            "pila", "pilas", "pile", "piles", "stapel", "стак", "стака", "стаков");
    private static final Set<String> HALF = Set.of("half", "meia", "media", "demi", "halbes", "halbe", "пол");
    private static final Set<String> ALL_OF_IT = Set.of("all", "todo", "todos", "toda", "todas", "tout", "tous",
            "toutes", "alle", "alles", "все", "всё", "全部");
    private static final Pattern DIGITS = Pattern.compile("(?<![\\d.,])(\\d{1,6})(?![\\d.,]\\d)");
    /** A numeral counts things only with a counter after it: 一緒に is "together", 十分 "enough". */
    private static final Pattern KANJI = Pattern.compile("([一二两三四五六七八九十]+)(?=[つ个個本枚匹杯頭头羽冊册台件把块塊只隻根张張])");
    /** "1.5 stacks", "2,5 pilhas": a decimal count of stacks or dozens. */
    private static final Pattern DECIMAL = Pattern.compile("(\\d+)[.,](\\d+)\\s*(\\p{L}+)");

    static {
        words(List.of("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven",
                "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty"));
        words(List.of("", "dois", "tres", "quatro", "cinco", "seis", "sete", "oito", "nove", "dez", "onze", "doze",
                "treze", "catorze", "quinze", "dezesseis", "dezessete", "dezoito", "dezenove", "vinte"));
        words(List.of("uno", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once",
                "doce", "trece", "catorce", "quince", "dieciseis", "diecisiete", "dieciocho", "diecinueve", "veinte"));
        words(List.of("", "deux", "trois", "quatre", "cinq", "six", "sept", "huit", "neuf", "dix", "onze", "douze",
                "treize", "quatorze", "quinze", "seize", "dix-sept", "dix-huit", "dix-neuf", "vingt"));
        words(List.of("eins", "zwei", "drei", "vier", "funf", "sechs", "sieben", "acht", "neun", "zehn", "elf",
                "zwolf", "dreizehn", "vierzehn", "funfzehn", "sechzehn", "siebzehn", "achtzehn", "neunzehn", "zwanzig"));
        words(List.of("один", "два", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять", "десять",
                "одиннадцать", "двенадцать", "тринадцать", "четырнадцать", "пятнадцать", "шестнадцать",
                "семнадцать", "восемнадцать", "девятнадцать", "двадцать"));
        WORDS.put("две", 2);
        WORDS.put("duas", 2);
        WORDS.put("catorze", 14);
        WORDS.put("quatorze", 14);
        WORDS.put("dezasseis", 16);
        WORDS.put("dezassete", 17);
        WORDS.put("dezanove", 19);
    }

    private AmountAsked() {
    }

    private static void words(List<String> oneToTwenty) {
        for (int i = 0; i < oneToTwenty.size(); i++) {
            if (!oneToTwenty.get(i).isEmpty()) {
                WORDS.putIfAbsent(normalise(oneToTwenty.get(i)), i + 1);
            }
        }
    }

    /** The count in the player's words, if they said one; bounded to {@link #MAX}. */
    public static OptionalInt in(String message) {
        String text = normalise(message);
        Matcher decimal = DECIMAL.matcher(text);
        while (decimal.find()) {
            String unit = decimal.group(3);
            if (STACKS.contains(unit) || DOZEN.contains(unit)) {
                double amount = Double.parseDouble(decimal.group(1) + "." + decimal.group(2));
                return bounded((int) Math.round(amount * (STACKS.contains(unit) ? STACK : 12)));
            }
        }
        List<String> tokens = List.of(text.split("[^\\p{L}\\p{N}-]+"));
        for (int i = 0; i < tokens.size(); i++) {
            String token = tokens.get(i);
            if (STACKS.contains(token)) {
                boolean half = i > 0 && (HALF.contains(tokens.get(i - 1)) || i > 1 && HALF.contains(tokens.get(i - 2)));
                return bounded(half ? STACK / 2 : STACK * countBefore(tokens, i).orElse(1));
            }
            if (DOZEN.contains(token)) {
                boolean half = i > 0 && (HALF.contains(tokens.get(i - 1)) || i > 1 && HALF.contains(tokens.get(i - 2)));
                return bounded(half ? 6 : 12 * countBefore(tokens, i).orElse(1));
            }
        }
        Matcher digits = DIGITS.matcher(text);
        if (digits.find()) {
            return bounded(Integer.parseInt(digits.group(1)));
        }
        for (String token : tokens) {
            Integer word = WORDS.get(token);
            if (word != null) {
                return bounded(word);
            }
        }
        Matcher kanji = KANJI.matcher(text);
        if (kanji.find()) {
            return bounded(kanji(kanji.group(1)));
        }
        for (String token : tokens) {
            if (ALL_OF_IT.contains(token)) {
                return OptionalInt.of(ALL);
            }
        }
        return text.contains("全部") ? OptionalInt.of(ALL) : OptionalInt.empty();
    }

    /** One tool, weapon or piece of armour; four of anything else. */
    public static int orDefault(OptionalInt asked, boolean singleThing) {
        return asked.orElse(singleThing ? 1 : 4);
    }

    private static OptionalInt countBefore(List<String> tokens, int index) {
        if (index == 0) {
            return OptionalInt.empty();
        }
        String before = tokens.get(index - 1);
        if (before.matches("\\d{1,6}")) {
            return OptionalInt.of(Integer.parseInt(before));
        }
        Integer word = WORDS.get(before);
        return word == null ? OptionalInt.empty() : OptionalInt.of(word);
    }

    private static int kanji(String numeral) {
        String digits = "一二三四五六七八九";
        int ten = numeral.indexOf('十');
        if (ten < 0) {
            char single = numeral.charAt(0) == '两' ? '二' : numeral.charAt(0);
            return digits.indexOf(single) + 1;
        }
        int tens = ten == 0 ? 1 : digits.indexOf(numeral.charAt(0)) + 1;
        int units = ten == numeral.length() - 1 ? 0 : digits.indexOf(numeral.charAt(ten + 1)) + 1;
        return tens * 10 + units;
    }

    private static OptionalInt bounded(int count) {
        return count <= 0 ? OptionalInt.empty() : OptionalInt.of(Math.min(count, MAX));
    }

    private static String normalise(String message) {
        // Accents off for the Latin languages ("três", "fünf"); kana keeps its marks, which hold no digits.
        String decomposed = Normalizer.normalize(message.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return Normalizer.normalize(decomposed.replaceAll("(?<=\\p{IsLatin})\\p{M}+", ""), Normalizer.Form.NFC);
    }
}
