package dev.lohrel.plasticmemories.network;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

final class SkillClientPayloadHandlerTest {
    private static final SkillResultPayload STARTED =
            new SkillResultPayload(UUID.randomUUID(), 1L, SkillId.HUG, SkillResultCode.STARTED);

    @AfterEach
    void backToDefault() {
        DeveloperMode.set(false);
        DirectRequests.clear();
    }

    @Test
    void playersSeeTheNpcActNotAReportOfIt() {
        assertTrue(SkillClientPayloadHandler.messageFor(STARTED).isEmpty());
    }

    /** "/plasticmemories do bath" with no water nearby must not simply do nothing. */
    @Test
    void aCommandTypedByThePlayerAlwaysGetsItsAnswer() {
        DirectRequests.remember(7L);
        SkillResultPayload noWater = new SkillResultPayload(UUID.randomUUID(), 7L, SkillId.BATH, SkillResultCode.NO_TARGET);

        assertTrue(SkillClientPayloadHandler.messageFor(noWater).orElseThrow().contains("No shallow water"));
    }

    @Test
    void theAnswerToACommandIsForgottenOnceItHasEnded() {
        DirectRequests.remember(8L);
        SkillClientPayloadHandler.messageFor(new SkillResultPayload(UUID.randomUUID(), 8L, SkillId.HUG, SkillResultCode.SUCCESS));

        assertTrue(SkillClientPayloadHandler.messageFor(
                new SkillResultPayload(UUID.randomUUID(), 8L, SkillId.HUG, SkillResultCode.SUCCESS)).isEmpty());
    }

    /** What to fix in the world is the player's to know: shown to everyone, not only developers. */
    @Test
    void setupProblemsAreShownToEveryPlayer() {
        DeveloperMode.set(false);
        for (SkillResultCode setup : List.of(SkillResultCode.KITCHEN_NOT_MARKED, SkillResultCode.STORAGE_NOT_MARKED,
                SkillResultCode.BEDROOM_NOT_MARKED, SkillResultCode.NO_CONTAINER, SkillResultCode.NO_FURNACE)) {
            assertTrue(SkillClientPayloadHandler.messageFor(new SkillResultPayload(UUID.randomUUID(), 99L,
                    SkillId.GIVE_FOOD, setup)).orElseThrow().contains("Home Deed"), setup.name());
        }
        assertTrue(SkillClientPayloadHandler.messageFor(new SkillResultPayload(UUID.randomUUID(), 99L, SkillId.FOLLOW,
                SkillResultCode.NO_PATH)).isEmpty());
    }

    /** She stood holding it and nothing said why (play, 2026-11-28): the player needs to know to come closer. */
    @Test
    void anAskerSheCouldNotReachIsToldAtOnce() {
        DeveloperMode.set(false);

        String message = SkillClientPayloadHandler.messageFor(new SkillResultPayload(UUID.randomUUID(), 99L, SkillId.COOK,
                SkillResultCode.ASKER_OUT_OF_REACH)).orElseThrow();

        assertTrue(message.contains("reach you"), message);
        assertTrue(message.contains("still has"), message);
    }

    @Test
    void developersCanStillReadWhatHappened() {
        DeveloperMode.set(true);
        assertTrue(SkillClientPayloadHandler.messageFor(STARTED).orElseThrow().contains("turns to you"));
    }
}
