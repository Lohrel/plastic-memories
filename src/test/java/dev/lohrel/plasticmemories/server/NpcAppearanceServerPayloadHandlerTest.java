package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lohrel.plasticmemories.network.NpcProfileResultCode;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class NpcAppearanceServerPayloadHandlerTest {
    private static final double NEAR = 4.0;
    private static final double FAR = ServerNpcs.INTERACTION_RANGE_SQUARED + 1.0;

    @Test
    void anyoneNearbyMayLookButOnlyADresserMayChange() {
        assertEquals(NpcProfileResultCode.SUCCESS,
                NpcAppearanceServerPayloadHandler.vet(true, NEAR, false, false));
        assertEquals(NpcProfileResultCode.PERMISSION_DENIED,
                NpcAppearanceServerPayloadHandler.vet(true, NEAR, false, true));
        assertEquals(NpcProfileResultCode.SUCCESS,
                NpcAppearanceServerPayloadHandler.vet(true, NEAR, true, true));
    }

    /** Nothing is said about who may dress an NPC the player cannot even reach, or that is not ours. */
    @Test
    void aMissingOrFarNpcIsReportedBeforePermission() {
        assertEquals(NpcProfileResultCode.INVALID_NPC,
                NpcAppearanceServerPayloadHandler.vet(false, NEAR, false, true));
        assertEquals(NpcProfileResultCode.OUT_OF_RANGE,
                NpcAppearanceServerPayloadHandler.vet(true, FAR, false, true));
        assertEquals(NpcProfileResultCode.OUT_OF_RANGE,
                NpcAppearanceServerPayloadHandler.vet(true, FAR, true, false));
    }

    /** Opening the editor is cheap and may be quick; each save is sent to everyone watching, so it waits longer. */
    @Test
    void savesAreSpacedFurtherApartThanLooks() {
        UUID player = UUID.randomUUID();
        NpcAppearanceServerPayloadHandler.reset();

        assertEquals(PlayerRequestLimiter.Admission.ACCEPTED,
                NpcAppearanceServerPayloadHandler.SAVES.admit(player, 1, 100));
        assertEquals(PlayerRequestLimiter.Admission.RATE_LIMITED,
                NpcAppearanceServerPayloadHandler.SAVES.admit(player, 2, 102));
        assertEquals(PlayerRequestLimiter.Admission.ACCEPTED,
                NpcAppearanceServerPayloadHandler.LOOKS.admit(player, 3, 102));
        assertEquals(PlayerRequestLimiter.Admission.ACCEPTED,
                NpcAppearanceServerPayloadHandler.SAVES.admit(player, 4, 100 + NpcAppearanceServerPayloadHandler.SAVE_COOLDOWN_TICKS));
        NpcAppearanceServerPayloadHandler.reset();
    }
}
