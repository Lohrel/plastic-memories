package dev.lohrel.plasticmemories.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.decision.ServerAnswer;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

final class SkillOutcomesTest {
    @Test
    void startedAndSucceededAreTheirOwnAnswers() {
        assertEquals(ServerAnswer.Kind.STARTED, SkillOutcomes.answer(SkillId.FOLLOW, SkillResultCode.STARTED).kind());
        assertEquals(ServerAnswer.Kind.DONE, SkillOutcomes.answer(SkillId.WAVE, SkillResultCode.SUCCESS).kind());
    }

    /** Every failure has a reason she can say, in her own voice, with no internal words. */
    @Test
    void everyFailureHasAReasonSheCanSay() {
        for (SkillResultCode code : SkillResultCode.values()) {
            if (code == SkillResultCode.STARTED || code == SkillResultCode.SUCCESS) {
                continue;
            }
            ServerAnswer answer = SkillOutcomes.answer(SkillId.COOK, code);
            assertEquals(ServerAnswer.Kind.FAILED, answer.kind(), code.name());
            assertFalse(answer.reason().isBlank(), code.name());
            assertFalse(answer.reason().toLowerCase().contains("npc"), code + ": " + answer.reason());
        }
    }

    @Test
    void nothingToWorkOnIsSaidPerSkill() {
        assertTrue(SkillOutcomes.answer(SkillId.BATH, SkillResultCode.NO_TARGET).reason().contains("water"));
        assertTrue(SkillOutcomes.answer(SkillId.PET_ANIMAL, SkillResultCode.NO_TARGET).reason().contains("animal"));
    }

    /** The first answer for a request settles it; a later one for the same request (its end) does not. */
    @Test
    void theFirstAnswerSettlesTheWaitingRequest() {
        UUID npc = UUID.randomUUID();
        CompletableFuture<SkillResultCode> waiting = PendingNpcRequests.SKILL_RESULTS.expect(npc, 9001L);

        SkillClientPayloadHandler.settle(new SkillResultPayload(npc, 9001L, SkillId.FOLLOW, SkillResultCode.STARTED));
        SkillClientPayloadHandler.settle(new SkillResultPayload(npc, 9001L, SkillId.FOLLOW, SkillResultCode.SUCCESS));

        assertEquals(SkillResultCode.STARTED, waiting.join());
    }

    @Test
    void anAnswerForAnotherNpcSettlesNothing() {
        UUID npc = UUID.randomUUID();
        CompletableFuture<SkillResultCode> waiting = PendingNpcRequests.SKILL_RESULTS.expect(npc, 9002L);

        SkillClientPayloadHandler.settle(new SkillResultPayload(UUID.randomUUID(), 9002L, SkillId.FOLLOW,
                SkillResultCode.STARTED));

        assertFalse(waiting.isDone());
        waiting.cancel(true);
    }
}
