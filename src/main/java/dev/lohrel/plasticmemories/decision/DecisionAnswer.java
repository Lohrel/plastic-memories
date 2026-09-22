package dev.lohrel.plasticmemories.decision;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * One typed answer: the option decided on, a probability for every option, and how clear-cut it was.
 * Same shape as Jev's and Laya's answers, so a model backend can fill it in unchanged.
 *
 * @param confidence the gap between the best and second-best option, 0 (a tie) to 1 (certain)
 */
public record DecisionAnswer<T>(T choice, Map<T, Double> probabilities, double confidence) {
    public DecisionAnswer {
        Objects.requireNonNull(choice, "choice");
        probabilities = Collections.unmodifiableMap(new LinkedHashMap<>(Objects.requireNonNull(probabilities, "probabilities")));
    }

    public double probabilityOf(T option) {
        return probabilities.getOrDefault(option, 0.0);
    }

    /** The option with the highest probability, which is not always the one decided on. */
    public T mostLikely() {
        return probabilities.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse(choice);
    }
}
