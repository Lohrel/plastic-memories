package dev.lohrel.plasticmemories.network;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.skill.SkillId;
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

    @Test
    void developersCanStillReadWhatHappened() {
        DeveloperMode.set(true);
        assertTrue(SkillClientPayloadHandler.messageFor(STARTED).orElseThrow().contains("turns to you"));
    }
}
