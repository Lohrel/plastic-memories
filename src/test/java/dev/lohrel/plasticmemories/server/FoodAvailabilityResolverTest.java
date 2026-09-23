package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lohrel.plasticmemories.npc.FoodAvailability;
import java.util.List;
import org.junit.jupiter.api.Test;

final class CookAvailabilityResolverTest {
    @Test
    void reportsAvailableForEligibleNpcWithFood() {
        FoodAvailability availability = FoodAvailabilityResolver.resolve(
                true, false, List.of(new FoodCandidate(2, 3, true)));

        assertEquals(FoodAvailability.AVAILABLE, availability);
    }

    @Test
    void reportsNoFoodForEligibleNpcWithoutFood() {
        FoodAvailability availability = FoodAvailabilityResolver.resolve(
                true, false, List.of(new FoodCandidate(2, 3, false)));

        assertEquals(FoodAvailability.NO_FOOD, availability);
    }

    @Test
    void reportsAvailableWhenNearbyContainerHasFood() {
        FoodAvailability availability = FoodAvailabilityResolver.resolve(
                true, false, List.of(new FoodCandidate(2, 3, false)), true);

        assertEquals(FoodAvailability.AVAILABLE, availability);
    }

    @Test
    void reportsBusyWithoutDisclosingWhyNpcIsUnavailable() {
        assertEquals(FoodAvailability.BUSY, FoodAvailabilityResolver.resolve(
                false, false, List.of(new FoodCandidate(2, 3, true))));
        assertEquals(FoodAvailability.BUSY, FoodAvailabilityResolver.resolve(
                true, true, List.of(new FoodCandidate(2, 3, true))));
    }
}
