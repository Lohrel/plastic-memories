package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class CookStartPlannerTest {
    @Test
    void searchesContainersWhenNpcHasNoFoodButContainersExist() {
        assertEquals(GiveFoodStartPlanner.Result.SEARCH_CONTAINERS, GiveFoodStartPlanner.resolve(false, 3));
    }

    @Test
    void deliversNpcFoodBeforeSearchingContainers() {
        assertEquals(GiveFoodStartPlanner.Result.DELIVER_NPC_FOOD, GiveFoodStartPlanner.resolve(true, 3));
    }

    @Test
    void reportsNoContainerWhenNpcHasNoFoodAndNothingCanBeSearched() {
        assertEquals(GiveFoodStartPlanner.Result.NO_CONTAINER, GiveFoodStartPlanner.resolve(false, 0));
    }
}
