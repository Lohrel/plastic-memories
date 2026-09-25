package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.network.NpcProfileResultCode;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.PartPixels;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

final class NpcPartServerPayloadHandlerTest {
    @Test
    void storingTheSamePartAgainIsASuccess() {
        assertEquals(NpcProfileResultCode.SUCCESS, NpcPartServerPayloadHandler.codeFor(NpcPartStore.Result.STORED));
        assertEquals(NpcProfileResultCode.SUCCESS,
                NpcPartServerPayloadHandler.codeFor(NpcPartStore.Result.ALREADY_STORED));
        assertEquals(NpcProfileResultCode.PART_LIMIT,
                NpcPartServerPayloadHandler.codeFor(NpcPartStore.Result.PLAYER_LIMIT));
        assertEquals(NpcProfileResultCode.PART_LIMIT,
                NpcPartServerPayloadHandler.codeFor(NpcPartStore.Result.WORLD_LIMIT));
        assertEquals(NpcProfileResultCode.STORAGE_READ_ONLY,
                NpcPartServerPayloadHandler.codeFor(NpcPartStore.Result.READ_ONLY));
    }

    /** A look is refused if it uses a drawn part the world does not have: nobody could see it. */
    @Test
    void aLookNeedsEveryDrawnPartItUses() {
        String stored = PartPixels.idOf(new byte[PartPixels.BYTES]);
        byte[] other = new byte[PartPixels.BYTES];
        other[3] = 1;
        String missing = PartPixels.idOf(other);
        NpcAppearance look = NpcAppearance.DEFAULT.withSkin(stored).withHair(missing);

        assertEquals(Optional.of(missing), NpcAppearanceServerPayloadHandler.firstMissing(look, Set.of(stored)::contains));
        assertTrue(NpcAppearanceServerPayloadHandler.firstMissing(NpcAppearance.DEFAULT.withSkin("tan"), id -> false)
                .isEmpty());
    }

    /**
     * A look's parts are uploaded one after another, each as soon as the last is answered: on a
     * single-player world that is well within one tick, so all five (four layers, the bath wear) must
     * get in. A sixth waits.
     */
    @Test
    void allOfALooksPartsMayArriveInOneTick() {
        NpcPartServerPayloadHandler.reset();
        UUID player = UUID.randomUUID();
        for (long id = 1; id <= 5; id++) {
            assertEquals(NpcProfileResultCode.SUCCESS, NpcPartServerPayloadHandler.admitUpload(player, id, 100));
        }
        assertEquals(NpcProfileResultCode.RATE_LIMITED, NpcPartServerPayloadHandler.admitUpload(player, 6, 100));
        assertEquals(NpcProfileResultCode.SUCCESS, NpcPartServerPayloadHandler.admitUpload(player, 7, 101));
        assertEquals(NpcProfileResultCode.REPLAYED, NpcPartServerPayloadHandler.admitUpload(player, 7, 102));
    }
}
