package dev.lohrel.plasticmemories.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.decision.ServerAnswer;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.skill.Fetching;
import dev.lohrel.plasticmemories.skill.ItemOrder;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Optional;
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

    /** ADR 021 and 025: she takes things only from her home, and says where she looked. */
    @Test
    void sheSaysSheHasNoHomeOrThatTheKitchenHadNone() {
        assertTrue(SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.NO_HOME).reason().contains("home"));
        assertTrue(SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.NO_FOOD).reason().contains("kitchen"));
        assertTrue(SkillOutcomes.answer(SkillId.COOK, SkillResultCode.NO_FURNACE).reason().contains("kitchen"));
        assertTrue(SkillOutcomes.answer(SkillId.COOK, SkillResultCode.NOTHING_TO_COOK).reason().contains("kitchen"));
        assertTrue(SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.NOT_A_MEMBER).reason().contains("home"));
    }

    /** The first answer for a request settles it; a later one for the same request (its end) does not. */
    @Test
    void theFirstAnswerSettlesTheWaitingRequest() {
        UUID npc = UUID.randomUUID();
        CompletableFuture<SkillResultPayload> waiting = PendingNpcRequests.SKILL_RESULTS.expect(npc, 9001L);

        SkillClientPayloadHandler.settle(new SkillResultPayload(npc, 9001L, SkillId.FOLLOW, SkillResultCode.STARTED));
        SkillClientPayloadHandler.settle(new SkillResultPayload(npc, 9001L, SkillId.FOLLOW, SkillResultCode.SUCCESS));

        assertEquals(SkillResultCode.STARTED, waiting.join().result());
    }

    @Test
    void anAnswerForAnotherNpcSettlesNothing() {
        UUID npc = UUID.randomUUID();
        CompletableFuture<SkillResultPayload> waiting = PendingNpcRequests.SKILL_RESULTS.expect(npc, 9002L);

        SkillClientPayloadHandler.settle(new SkillResultPayload(UUID.randomUUID(), 9002L, SkillId.FOLLOW,
                SkillResultCode.STARTED));

        assertFalse(waiting.isDone());
        waiting.cancel(true);
    }

    private static Optional<Fetching> ingots(int asked) {
        return Optional.of(new Fetching(Optional.of(new ItemOrder("minecraft:iron_ingot", asked)), "Iron Ingot",
                Optional.of(HomeArea.STORAGE), asked, true));
    }

    /** ADR 025: she says what she looked for and where, not only that there was nothing. */
    @Test
    void aFetchSaysWhatWasNotThereAndWhere() {
        String reason = SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.NO_ITEM, 0, ingots(12)).reason();
        assertTrue(reason.contains("Iron Ingot") && reason.contains("storage"), reason);
        String unnamed = SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.NO_ITEM, 0,
                Optional.of(new Fetching(Optional.empty(), "", Optional.empty(), 4, false))).reason();
        assertTrue(unnamed.contains("home"), unnamed);
        assertTrue(SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.NO_CONTAINER, 0, ingots(4)).reason()
                .contains("storage"));
    }

    /** "There were only 8": fewer than asked is said when she sets off, and how many when she is done. */
    @Test
    void fewerThanAskedIsSaid() {
        ServerAnswer fewer = SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.STARTED, 8, ingots(12));
        assertEquals(ServerAnswer.Kind.STARTED, fewer.kind());
        assertTrue(fewer.reason().contains("8") && fewer.reason().contains("12"), fewer.reason());

        assertEquals("", SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.STARTED, 12, ingots(12)).reason());

        // No number said: four by rule, and the reply must not tell the player they asked for four.
        String unsaid = SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.STARTED, 2,
                Optional.of(new Fetching(Optional.empty(), "", Optional.of(HomeArea.KITCHEN), 4, false))).reason();
        assertTrue(unsaid.contains("only 2") && !unsaid.contains("4"), unsaid);
        // Fewer than asked may be all she can carry, not all there is: she says what she brings, not why.
        assertFalse(fewer.reason().contains("there are"), fewer.reason());

        ServerAnswer done = SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.SUCCESS, 8, ingots(12));
        assertEquals(ServerAnswer.Kind.DONE, done.kind());
        assertTrue(done.reason().contains("8 Iron Ingot"), done.reason());
    }
}
