package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

final class CookFoodReservationTest {
    @Test
    void choosesFirstExistingFoodSlot() {
        var candidates = List.of(
                new FoodCandidate(0, 2, false),
                new FoodCandidate(1, 3, true),
                new FoodCandidate(2, 1, true));

        assertEquals(1, FoodPlanner.selectSlot(candidates).orElseThrow());
    }

    @Test
    void emptyAndNonFoodCandidatesCannotStartCook() {
        var candidates = List.of(
                new FoodCandidate(0, 0, true),
                new FoodCandidate(1, 4, false));

        assertTrue(FoodPlanner.selectSlot(candidates).isEmpty());
    }
}
