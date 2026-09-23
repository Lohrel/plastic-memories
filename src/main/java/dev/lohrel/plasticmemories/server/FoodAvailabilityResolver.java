package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.npc.FoodAvailability;
import java.util.List;

/** Turns the server's view of an NPC into the COOK hint the client puts in the prompt. */
public final class FoodAvailabilityResolver {
    private FoodAvailabilityResolver() {
    }

    public static FoodAvailability resolve(
            boolean eligible, boolean busy, List<FoodCandidate> candidates) {
        return resolve(eligible, busy, candidates, false);
    }

    public static FoodAvailability resolve(
            boolean eligible,
            boolean busy,
            List<FoodCandidate> candidates,
            boolean nearbyContainerHasFood) {
        // The client only needs to know "not now"; ineligible and busy both become BUSY.
        if (!eligible || busy) {
            return FoodAvailability.BUSY;
        }
        return FoodPlanner.selectSlot(candidates).isPresent() || nearbyContainerHasFood
                ? FoodAvailability.AVAILABLE
                : FoodAvailability.NO_FOOD;
    }
}
