package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class CookTaskLevelPolicyTest {
    @Test
    void requiresPlayerAndNpcToRemainInOriginLevel() {
        Object origin = new Object();

        assertTrue(TaskLevelPolicy.remainsInOrigin(origin, origin, origin));
        assertFalse(TaskLevelPolicy.remainsInOrigin(origin, new Object(), origin));
        assertFalse(TaskLevelPolicy.remainsInOrigin(origin, origin, new Object()));
    }
}
