package dev.lohrel.plasticmemories.decision;

import java.util.Objects;

/**
 * One built input: the token ids, and where each option's marker sits in them. The model scores
 * exactly those marker positions, one per option.
 */
public record DecisionSequence(int[] ids, int[] markers) {
    public DecisionSequence {
        Objects.requireNonNull(ids, "ids");
        Objects.requireNonNull(markers, "markers");
    }
}
