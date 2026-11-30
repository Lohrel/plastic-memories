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
    void theMealIsToldAsSheSetsOff() {
        String cooked = SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.STARTED, 0, Optional.empty(),
                SkillOutcomes.Where.HOME, Shortfall.NONE, MealFact.of(MealFact.Note.LUNCH_COOKED)).reason();
        assertTrue(cooked.contains("lunch time") && cooked.contains("two of you"), cooked);
        String notCooked = SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.STARTED, 1, Optional.empty(),
                SkillOutcomes.Where.HOME, Shortfall.NONE,
                new MealFact(MealFact.Note.DINNER_NOT_COOKED, Optional.of(SkillResultCode.NO_FUEL))).reason();
        assertTrue(notCooked.contains("dinner time") && notCooked.contains("nothing to burn"), notCooked);
        String snack = SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.STARTED, 2, Optional.empty(),
                SkillOutcomes.Where.HOME, Shortfall.NONE, MealFact.of(MealFact.Note.SNACK_BEFORE_DINNER)).reason();
        assertTrue(snack.contains("not a meal time") && snack.contains("dinner is from 17:00"), snack);
    }

    @Test
    void cookingForHerselfIsSaid() {
        String cooking = SkillOutcomes.answer(SkillId.EAT, SkillResultCode.STARTED, 0, Optional.empty(),
                SkillOutcomes.Where.HOME, Shortfall.NONE, MealFact.of(MealFact.Note.HERSELF_COOKING)).reason();
        assertTrue(cooking.contains("raw") && cooking.contains("cook it for yourself"), cooking);
    }

    @Test
    void theMealIsNotRepeatedWhenItEnds() {
        assertEquals("", SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.SUCCESS, 0, Optional.empty(),
                SkillOutcomes.Where.HOME, Shortfall.NONE, MealFact.of(MealFact.Note.LUNCH_COOKED)).reason());
    }

    @Test
    void aSnackIsNoShortfall() {
        Fetching food = new Fetching(java.util.Optional.empty(), "", java.util.Optional.empty(), 4, false);
        assertEquals(ServerAnswer.started(),
                SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.STARTED, 1, java.util.Optional.of(food)));
    }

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
    void sheKnowsSheStillHasWhatSheCouldNotHandOver() {
        String reason = SkillOutcomes.answer(SkillId.COOK, SkillResultCode.ASKER_OUT_OF_REACH).reason();

        assertTrue(reason.contains("could not get close enough"), reason);
        assertTrue(reason.contains("still have"), reason);
    }

    @Test
    void nothingToWorkOnIsSaidPerSkill() {
        assertTrue(SkillOutcomes.answer(SkillId.BATH, SkillResultCode.NO_TARGET).reason().contains("water"));
        assertTrue(SkillOutcomes.answer(SkillId.PET_ANIMAL, SkillResultCode.NO_TARGET).reason().contains("animal"));
    }

    /** ADR 025, 027: she says where she looked: her kitchen, or the chests around her when she has no home. */
    @Test
    void sheSaysWhereSheLooked() {
        assertTrue(SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.NO_FOOD).reason().contains("kitchen"));
        assertTrue(SkillOutcomes.answer(SkillId.COOK, SkillResultCode.NO_FURNACE).reason().contains("kitchen"));
        assertTrue(SkillOutcomes.answer(SkillId.COOK, SkillResultCode.NOTHING_TO_COOK).reason().contains("kitchen"));
        SkillOutcomes.Where around = SkillOutcomes.Where.AROUND_HER;
        assertTrue(SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.NO_FOOD, 0, Optional.empty(), around).reason()
                .contains("near you"));
        assertTrue(SkillOutcomes.answer(SkillId.COOK, SkillResultCode.NO_FURNACE, 0, Optional.empty(), around).reason()
                .contains("near you"));
        assertTrue(SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.NO_ITEM, 0, ingots(4), around).reason()
                .contains("near you"));
        assertTrue(SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.NO_CONTAINER, 0, ingots(4), around).reason()
                .contains("near you"));
    }

    /** An unmarked area, in her words: there is no such room in her home yet, not that it was empty. */
    @Test
    void anUnmarkedAreaIsARoomHerHomeDoesNotHaveYet() {
        assertTrue(SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.KITCHEN_NOT_MARKED).reason()
                .contains("no kitchen"));
        assertTrue(SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.STORAGE_NOT_MARKED, 0, ingots(4)).reason()
                .contains("no storage"));
    }

    /** A chest the player may not open is the server's protection: she says so, not that it was empty. */
    @Test
    void protectedChestsAreSaidToBe() {
        String reason = SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.CONTAINERS_PROTECTED).reason();
        assertTrue(reason.contains("not allowed"), reason);
        String blocked = SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.CONTAINERS_BLOCKED).reason();
        assertTrue(blocked.contains("in the way"), blocked);
    }

    /** Without her own axe or rod (ADR 027 §1) she says which she lacks, not that there is nothing to work on. */
    @Test
    void noToolNamesTheToolSheLacks() {
        String chop = SkillOutcomes.answer(SkillId.CHOP, SkillResultCode.NO_TOOL).reason();
        assertTrue(chop.contains("no axe"), chop);
        String fish = SkillOutcomes.answer(SkillId.FISH, SkillResultCode.NO_TOOL).reason();
        assertTrue(fish.contains("no fishing rod"), fish);
    }

    /** What she carries is not part of a fetch: told none was there, she is not told she carries none. */
    @Test
    void aFetchFindingNoneDoesNotSpeakForHerPack() {
        String reason = SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.NO_ITEM, 0, ingots(4)).reason();
        assertFalse(reason.contains("carry"), reason);
    }

    /** Her home in another world: she looked around her, and is told so. */
    @Test
    void awayFromHomeSheLooksAroundHer() {
        assertEquals(SkillOutcomes.Where.AROUND_HER, SkillOutcomes.Where.of(dev.lohrel.plasticmemories.npc.HomeContents.Access.AWAY));
    }

    /** Nothing named that she could look for: she asks, rather than claim there is none. */
    @Test
    void notSureWhichItemIsSaid() {
        ServerAnswer unsure = SkillOutcomes.notSureWhichItem();
        assertEquals(ServerAnswer.Kind.FAILED, unsure.kind());
        assertTrue(unsure.reason().contains("which"), unsure.reason());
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

    /**
     * Play, 2026-11-27: told only "you can bring only 3", she said "I can spare three": stingy, when only
     * three were there. When the server says why there are fewer, she is told why.
     */
    @Test
    void whyThereAreFewerIsSaidWhenKnown() {
        String onlyThere = SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.STARTED, 7, ingots(8),
                SkillOutcomes.Where.HOME, Shortfall.ONLY_THERE).reason();
        String canCarry = SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.STARTED, 130, ingots(576),
                SkillOutcomes.Where.HOME, Shortfall.CAN_CARRY).reason();
        String around = SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.STARTED, 7, ingots(8),
                SkillOutcomes.Where.AROUND_HER, Shortfall.ONLY_THERE).reason();

        assertTrue(onlyThere.contains("there are only 7 Iron Ingot in the storage") && onlyThere.contains("8"), onlyThere);
        assertTrue(canCarry.contains("you can carry only 130 Iron Ingot"), canCarry);
        assertTrue(around.contains("in the chests near you"), around);
        String carried = SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.STARTED, 8, ingots(12),
                SkillOutcomes.Where.HOME, Shortfall.ALL_THERE_IS).reason();
        assertTrue(carried.contains("8 Iron Ingot is all there is, counting what you carry"), carried);
        String one = SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.STARTED, 1, ingots(3),
                SkillOutcomes.Where.HOME, Shortfall.ONLY_THERE).reason();
        assertTrue(one.contains("there is only 1 Iron Ingot"), one);
    }

    /** "There were only 8": fewer than asked is said when she sets off, and how many when she is done. */
    @Test
    void fewerThanAskedIsSaid() {
        ServerAnswer fewer = SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.STARTED, 8, ingots(12));
        assertEquals(ServerAnswer.Kind.STARTED, fewer.kind());
        assertTrue(fewer.reason().contains("8") && fewer.reason().contains("12"), fewer.reason());

        assertEquals("", SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.STARTED, 12, ingots(12)).reason());

        // No number said: four by rule, and the reply must not tell the player they asked for four. (Food
        // with nothing named is a snack of one or two, never short: aSnackIsNoShortfall.)
        String unsaid = SkillOutcomes.answer(SkillId.GIVE_FOOD, SkillResultCode.STARTED, 2,
                Optional.of(new Fetching(Optional.empty(), "Apple", Optional.of(HomeArea.KITCHEN), 4, false))).reason();
        assertTrue(unsaid.contains("only 2") && !unsaid.contains("4"), unsaid);
        // Fewer than asked may be all she can carry, not all there is: she says what she brings, not why.
        assertFalse(fewer.reason().contains("there are"), fewer.reason());

        ServerAnswer done = SkillOutcomes.answer(SkillId.FETCH_ITEM, SkillResultCode.SUCCESS, 8, ingots(12));
        assertEquals(ServerAnswer.Kind.DONE, done.kind());
        assertTrue(done.reason().contains("8 Iron Ingot"), done.reason());
    }
}
