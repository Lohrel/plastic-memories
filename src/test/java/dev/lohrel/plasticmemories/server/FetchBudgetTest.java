package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

final class FetchBudgetTest {
    private static final UUID PLAYER = UUID.randomUUID();

    /** Requests sent a tick apart can arrive together; a few per tick are fine, a flood is not. */
    @Test
    void aFewPerTickArriveAndTheRestWait() {
        FetchBudget budget = new FetchBudget(4);
        for (int i = 0; i < 4; i++) {
            assertTrue(budget.allow(PLAYER, 10));
        }
        assertFalse(budget.allow(PLAYER, 10));
        assertTrue(budget.allow(PLAYER, 11));
    }

    @Test
    void eachPlayerHasTheirOwn() {
        FetchBudget budget = new FetchBudget(1);
        assertTrue(budget.allow(PLAYER, 10));
        assertTrue(budget.allow(UUID.randomUUID(), 10));
    }
}
