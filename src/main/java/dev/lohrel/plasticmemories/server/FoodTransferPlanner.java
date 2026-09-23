package dev.lohrel.plasticmemories.server;

import java.util.List;
import java.util.function.IntUnaryOperator;

/** Chooses which food slot to take from and how many items, given how much room the destination has. */
public final class FoodTransferPlanner {
    private FoodTransferPlanner() {
    }

    public static FoodTransferPlan plan(
            List<FoodCandidate> candidates, int destinationCapacity, int maximumQuantity) {
        return plan(candidates, ignored -> destinationCapacity, maximumQuantity);
    }

    public static FoodTransferPlan plan(
            List<FoodCandidate> candidates,
            IntUnaryOperator destinationCapacityBySourceSlot,
            int maximumQuantity) {
        if (maximumQuantity <= 0) {
            throw new IllegalArgumentException("maximumQuantity must be positive");
        }
        boolean foundFood = false;
        for (FoodCandidate candidate : candidates) {
            if (!candidate.matches() || candidate.count() <= 0) {
                continue;
            }
            foundFood = true;
            int destinationCapacity = destinationCapacityBySourceSlot.applyAsInt(candidate.slot());
            if (destinationCapacity > 0) {
                return FoodTransferPlan.ready(
                        candidate.slot(), Math.min(Math.min(candidate.count(), destinationCapacity), maximumQuantity));
            }
        }
        return FoodTransferPlan.failed(foundFood
                ? FoodTransferPlan.Result.INVENTORY_FULL
                : FoodTransferPlan.Result.NO_FOOD);
    }
}
