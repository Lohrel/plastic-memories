package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * The built-in decision engine: free, offline and instant. It reads the request by matching trigger
 * phrases (the model replaces exactly that when installed), takes whether she agrees from Willingness,
 * and works out the tone of the reply from her state.
 */
public final class WeightedDecisionEngine implements DecisionEngine {
    /**
     * Two skills whose phrases both matched are a coin flip: "come here" matches following and
     * waiting equally, and guessing sends the NPC walking or roots it to the spot.
     */
    private static final double MINIMUM_CONFIDENCE = 0.15;
    /** A trigger match this strong outweighs the "they asked for nothing" baseline. */
    private static final double INTENT_MATCH_WEIGHT = 2.5;
    private static final double INTENT_NONE_BASE = 0.8;

    @Override
    public CompletableFuture<DecisionResult> decide(DecisionRequest request) {
        DecisionAnswer<SkillId> intent = intent(request);
        return CompletableFuture.completedFuture(new DecisionResult(
                Willingness.of(request.state(), intent.choice()), intent, tone(request.state())));
    }

    /**
     * Phrase matching: crude, but it only has to tell "bring me food" from "nice weather". Triggers
     * are phrases rather than words because single common words fire constantly in ordinary talk
     * ("did the zombie hit you?" is not a request to be punched). A model backend replaces exactly
     * this method's job with real understanding.
     */
    private DecisionAnswer<SkillId> intent(DecisionRequest request) {
        String message = normalise(request.playerMessage());
        Map<SkillId, Double> scores = new LinkedHashMap<>();
        scores.put(SkillId.NONE, INTENT_NONE_BASE);
        for (SkillId skill : request.availableSkills()) {
            if (skill == SkillId.NONE) {
                continue;
            }
            long matches = skill.triggers().stream().filter(trigger -> message.contains(normalise(trigger))).count();
            if (matches > 0) {
                scores.put(skill, INTENT_MATCH_WEIGHT * (1 + Math.log(matches)));
            }
        }
        DecisionAnswer<SkillId> answer = best(softmax(scores));
        return DecisionEngine.onlyIfSure(answer, answer.confidence() >= MINIMUM_CONFIDENCE);
    }

    /** How the reply should read. Deterministic: tone follows from state, it is not a dice roll. */
    private DecisionAnswer<Tone> tone(NpcState state) {
        double warmth = state.relationship() / 100.0
                + 0.7 * state.mood().score() / 100.0
                // Temperament colours how someone speaks; it is not a reason to dislike a stranger,
                // so it counts for less than what has actually passed between the two of them.
                + 0.5 * state.disposition().willingness();
        Map<Tone, Double> scores = new EnumMap<>(Tone.class);
        scores.put(Tone.WARM, 2.0 * warmth);
        scores.put(Tone.NEUTRAL, 0.6 - Math.abs(warmth) * 1.2);
        if (coldnessIsEarned(state)) {
            scores.put(Tone.CURT, -0.2 - 1.6 * warmth + (state.busy() ? 0.5 : 0) + (1 - state.energy() / 100.0));
            // Mild dislike is curt; real hatred is hostile, so this has to out-run CURT at the bottom.
            scores.put(Tone.HOSTILE, -1.0 - 3.0 * warmth);
        }
        return best(softmax(scores));
    }

    /**
     * Whether this NPC has a reason to be cold. Nought is a stranger, not an enemy: the scale runs
     * below zero for people who have earned it, and a villager meeting someone for the first time
     * should be reserved at worst. Being in a foul mood counts as a reason too.
     */
    private static boolean coldnessIsEarned(NpcState state) {
        return state.relationship() < 0 || state.mood().score() <= NpcMood.ANNOYED.score();
    }

    /** Surrounding spaces let a phrase match on word boundaries without a regular expression. */
    private static String normalise(String text) {
        StringBuilder normalised = new StringBuilder(" ");
        for (char character : text.toLowerCase(Locale.ROOT).toCharArray()) {
            normalised.append(Character.isLetterOrDigit(character) ? character : ' ');
        }
        return normalised.append(' ').toString().replaceAll("\\s+", " ");
    }

    /** Takes the most likely option, for answers that should not wobble between identical situations. */
    private static <T> DecisionAnswer<T> best(Map<T, Double> probabilities) {
        T best = probabilities.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .orElseThrow(() -> new IllegalArgumentException("no options to choose from"))
                .getKey();
        return new DecisionAnswer<>(best, probabilities, margin(probabilities));
    }

    /** How far ahead the best option is: 0 means a tie, 1 means certainty. */
    private static <T> double margin(Map<T, Double> probabilities) {
        List<Double> sorted = new ArrayList<>(probabilities.values());
        sorted.sort(Comparator.reverseOrder());
        if (sorted.isEmpty()) {
            throw new IllegalArgumentException("no options to choose from");
        }
        return sorted.size() == 1 ? 1.0 : sorted.get(0) - sorted.get(1);
    }

    private static <T> Map<T, Double> softmax(Map<T, Double> scores) {
        double highest = scores.values().stream().mapToDouble(Double::doubleValue).max()
                .orElseThrow(() -> new IllegalArgumentException("no options to score"));
        Map<T, Double> exponentials = new LinkedHashMap<>();
        double total = 0;
        for (Map.Entry<T, Double> score : scores.entrySet()) {
            double value = Math.exp(score.getValue() - highest);
            exponentials.put(score.getKey(), value);
            total += value;
        }
        Map<T, Double> probabilities = new LinkedHashMap<>();
        for (Map.Entry<T, Double> exponential : exponentials.entrySet()) {
            probabilities.put(exponential.getKey(), exponential.getValue() / total);
        }
        return probabilities;
    }
}
