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
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.random.RandomGenerator;

/**
 * The built-in decision engine: free, offline and instant. Each outcome gets a score from the NPC's
 * state, the scores become probabilities, and one is drawn from them, so the same situation doesn't
 * always play out the same way.
 *
 * <p>The numbers below are tuning, not logic. Raising a weight makes that factor matter more.
 */
public final class WeightedDecisionEngine implements DecisionEngine {
    // How willing they are before anything else is considered.
    private static final double BASE_OBEY = 1.2;
    private static final double BASE_REFUSE = -0.2;
    private static final double BASE_DELAY = -0.4;
    private static final double BASE_IGNORE = -1.2;
    // Liking the player matters roughly twice as much as anything else.
    private static final double RELATIONSHIP_WEIGHT = 1.8;
    private static final double MOOD_WEIGHT = 1.2;
    private static final double ENERGY_WEIGHT = 1.4;
    private static final double DISPOSITION_WEIGHT = 1.5;
    private static final double BUSY_PENALTY = 1.6;
    private static final double NIGHT_PENALTY = 0.6;
    // Being busy or tired turns into "later" only if they were willing in the first place.
    private static final double DELAY_BUSY = 2.0;
    private static final double DELAY_TIRED = 1.2;
    // Ignoring is for real hostility, so it only starts to count once they dislike the player.
    private static final double IGNORE_RELATIONSHIP = 3.2;
    private static final double IGNORE_MOOD = 1.2;
    /**
     * Two skills whose phrases both matched are a coin flip: "come here" matches following and
     * waiting equally, and guessing sends the NPC walking or roots it to the spot.
     */
    private static final double MINIMUM_CONFIDENCE = 0.15;
    /** A trigger match this strong outweighs the "they asked for nothing" baseline. */
    private static final double INTENT_MATCH_WEIGHT = 2.5;
    private static final double INTENT_NONE_BASE = 0.8;
    private final RandomGenerator random;

    public WeightedDecisionEngine(RandomGenerator random) {
        this.random = Objects.requireNonNull(random, "random");
    }

    @Override
    public CompletableFuture<DecisionResult> decide(DecisionRequest request) {
        DecisionAnswer<SkillId> intent = intent(request);
        // Nothing was asked for, so there is nothing to refuse: small talk must not be met with a
        // one-in-five chance of being ignored.
        DecisionAnswer<Compliance> compliance = intent.choice() == SkillId.NONE
                ? certain(Compliance.OBEY)
                : compliance(request.state(), intent.choice());
        return CompletableFuture.completedFuture(new DecisionResult(compliance, intent, tone(request.state())));
    }

    private DecisionAnswer<Compliance> compliance(NpcState state, SkillId asked) {
        double relationship = state.relationship() / 100.0;
        double mood = state.mood().score() / 100.0;
        double energy = state.energy() / 100.0;
        double disposition = state.disposition().willingness();
        double effort = asked.effort();
        double busy = state.busy() ? 1 : 0;

        // Are they minded to help at all? Everything "later"-ish is gated on this, because someone
        // who dislikes you doesn't offer to do it tomorrow, they just say no.
        double willingness = sigmoid(2 * (relationship + disposition + mood * 0.5));

        Map<Compliance, Double> scores = new EnumMap<>(Compliance.class);
        scores.put(Compliance.OBEY, BASE_OBEY
                + RELATIONSHIP_WEIGHT * relationship
                + MOOD_WEIGHT * mood
                + ENERGY_WEIGHT * energy
                + DISPOSITION_WEIGHT * disposition
                - BUSY_PENALTY * busy
                - (state.night() ? NIGHT_PENALTY : 0)
                - effort);
        scores.put(Compliance.REFUSE, BASE_REFUSE
                - (RELATIONSHIP_WEIGHT + 0.2) * relationship
                - (MOOD_WEIGHT + 0.2) * mood
                - 0.6 * energy
                - DISPOSITION_WEIGHT * disposition
                + 0.4 * busy
                + effort * 0.5);
        scores.put(Compliance.DELAY, BASE_DELAY
                + 0.8 * relationship
                + 0.2 * mood
                + willingness * (DELAY_BUSY * busy + DELAY_TIRED * (1 - energy))
                + (state.night() ? 0.8 : 0));
        scores.put(Compliance.IGNORE, BASE_IGNORE
                + IGNORE_RELATIONSHIP * Math.max(0, -relationship)
                + IGNORE_MOOD * Math.max(0, -mood)
                + 0.5 * busy);
        return sample(softmax(scores));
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
            // A skill the NPC would never entertain from this player is not an option at all.
            if (skill == SkillId.NONE || !skill.allowedAt(request.state().relationship())) {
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

    private static <T> DecisionAnswer<T> certain(T choice) {
        return new DecisionAnswer<>(choice, Map.of(choice, 1.0), 1.0);
    }

    /** Draws one option at random, weighted by the probabilities. */
    private <T> DecisionAnswer<T> sample(Map<T, Double> probabilities) {
        // Synchronised because RandomGenerator implementations are generally not thread-safe and
        // decisions are made from whichever thread the conversation happens to be on.
        double roll;
        synchronized (this) {
            roll = random.nextDouble();
        }
        double cumulative = 0;
        T drawn = null;
        for (Map.Entry<T, Double> option : probabilities.entrySet()) {
            cumulative += option.getValue();
            drawn = option.getKey();
            if (roll < cumulative) {
                break;
            }
        }
        return new DecisionAnswer<>(drawn, probabilities, margin(probabilities));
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

    private static double sigmoid(double value) {
        return 1 / (1 + Math.exp(-value));
    }
}
