package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class NpcProfileAuthorizationTest {
    @Test
    void allowsOnlyOperatorsOrSingleplayerOwnersToEdit() {
        assertTrue(NpcProfileAuthorization.canEdit(true, false));
        assertTrue(NpcProfileAuthorization.canEdit(false, true));
        assertFalse(NpcProfileAuthorization.canEdit(false, false));
    }

    /** Dressing an NPC (ADR 017): operators, the host, and whoever placed it; nobody else. */
    @Test
    void theOwnerMayDressTheirNpcButNotEditItsSharedProfile() {
        assertTrue(NpcProfileAuthorization.canDress(false, false, true));
        assertTrue(NpcProfileAuthorization.canDress(true, false, false));
        assertTrue(NpcProfileAuthorization.canDress(false, true, false));
        assertFalse(NpcProfileAuthorization.canDress(false, false, false));
    }
}
