package dev.lohrel.plasticmemories.server;

import java.util.List;
import java.util.OptionalInt;

/** Picks the first inventory slot that holds food. */
public final class FoodPlanner {
    private FoodPlanner() {
    }

    public static OptionalInt selectSlot(List<FoodCandidate> candidates) {
        return candidates.stream()
                .filter(candidate -> candidate.matches() && candidate.count() > 0)
                .mapToInt(FoodCandidate::slot)
                .findFirst();
    }
}
