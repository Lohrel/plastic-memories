package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.npc.NpcDisposition;
import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.provider.PromptBuilder;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

final class DecisionDirectionTest {
    @Test
    void agreeingReadsAsAgreeingAndCarriesNoExcuses() {
        String direction = DecisionDirection.describe(
                decision(Compliance.OBEY, SkillId.COOK, Tone.WARM),
                state(70, NpcMood.HAPPY, 90, Optional.empty(), false), true);

        assertTrue(direction.contains("agreed to cook"), direction);
        assertTrue(direction.contains("warmly"), direction);
        assertFalse(direction.contains("Why:"), "an NPC who agrees needs no reasons: " + direction);
    }

    /** A refusal gives its real reasons (Willingness), and only those: the dark is no reason to say no. */
    @Test
    void refusingExplainsItselfFromTheState() {
        String direction = DecisionDirection.describe(
                decision(Compliance.REFUSE, SkillId.CHOP, Tone.HOSTILE),
                state(-60, NpcMood.MISERABLE, 10, Optional.empty(), true), true);

        assertTrue(direction.contains("refusing"), direction);
        assertTrue(direction.contains("you dislike this player"), direction);
        assertTrue(direction.contains("foul mood"), direction);
        assertTrue(direction.contains("worn out"), direction);
        assertFalse(direction.contains("dark"), direction);
        assertTrue(direction.contains("hostility"), direction);
    }

    @Test
    void aKissFromSomeoneNotCloseIsRefusedAsAKiss() {
        String direction = DecisionDirection.describe(
                decision(Compliance.REFUSE, SkillId.KISS, Tone.NEUTRAL),
                state(30, NpcMood.CONTENT, 80, Optional.empty(), false), true);

        assertTrue(direction.contains("refusing to kiss the player"), direction);
        assertTrue(direction.contains("not close enough to this player"), direction);
    }

    /**
     * Read as nothing only because the model was unsure: she is not told nothing was asked, which
     * leaves her to explain the request away, but that it may have been, and to ask.
     */
    @Test
    void anUnsureReadingIsToldAsUnsure() {
        DecisionResult unsure = new DecisionResult(
                new DecisionAnswer<>(Compliance.OBEY, Map.of(Compliance.OBEY, 1.0), 1.0),
                new DecisionAnswer<>(SkillId.NONE, Map.of(SkillId.FOLLOW, 0.45, SkillId.NONE, 0.35), 0.1),
                new DecisionAnswer<>(Tone.NEUTRAL, Map.of(Tone.NEUTRAL, 1.0), 1.0));
        String direction = DecisionDirection.describe(unsure, state(70, NpcMood.CONTENT, 80, Optional.empty(), false),
                true);

        assertTrue(direction.contains("may be asking you to come along with the player"), direction);
        assertFalse(direction.contains("not asking you to do anything"), direction);
        assertFalse(direction.contains("cannot"), direction);
    }

    /** Half-read as a kiss from a stranger, or as something not built: nothing to offer, so no offer. */
    @Test
    void anUnsureReadingOffersOnlyWhatSheWouldDo() {
        NpcState stranger = state(0, NpcMood.CONTENT, 80, Optional.empty(), false);
        String kiss = DecisionDirection.describe(unsure(SkillId.KISS), stranger, true);
        String mining = DecisionDirection.describe(unsure(SkillId.PROSPECT),
                state(70, NpcMood.CONTENT, 80, Optional.empty(), false), true);

        assertFalse(kiss.contains("may be asking"), kiss);
        assertFalse(mining.contains("may be asking"), mining);
    }

    private static DecisionResult unsure(SkillId nearly) {
        return new DecisionResult(
                new DecisionAnswer<>(Compliance.OBEY, Map.of(Compliance.OBEY, 1.0), 1.0),
                new DecisionAnswer<>(SkillId.NONE, Map.of(nearly, 0.45, SkillId.NONE, 0.35), 0.1),
                new DecisionAnswer<>(Tone.NEUTRAL, Map.of(Tone.NEUTRAL, 1.0), 1.0));
    }

    /** Not built: beyond her, and that is the whole story, not "beyond you, because you dislike them". */
    @Test
    void somethingNotBuiltGivesNoOtherReasons() {
        String direction = DecisionDirection.describe(decision(Compliance.REFUSE, SkillId.PROSPECT, Tone.NEUTRAL),
                state(-60, NpcMood.CONTENT, 80, Optional.empty(), false), false);

        assertTrue(direction.contains("beyond you"), direction);
        assertFalse(direction.contains("Why:"), direction);
    }

    @Test
    void aRequestBeyondHerIsSaidToBe() {
        DecisionResult beyond = decision(Compliance.OBEY, SkillId.NONE, Tone.NEUTRAL).beyondHer();
        String direction = DecisionDirection.describe(beyond, state(70, NpcMood.CONTENT, 80, Optional.empty(), false),
                true);

        assertTrue(direction.contains("beyond you"), direction);
        assertFalse(direction.contains("making conversation"), direction);
    }

    /** "Look at that!" only works if the NPC is told what "that" is. */
    @Test
    void anNpcWhoLooksIsToldWhatTheySee() {
        String scene = "The player is pointing at a creeper, about 12 blocks away.";
        String looking = DecisionDirection.describe(
                decision(Compliance.OBEY, SkillId.LOOK_THERE, Tone.NEUTRAL),
                state(50, NpcMood.CONTENT, 80, Optional.empty(), false), true, scene);
        String refusing = DecisionDirection.describe(
                decision(Compliance.REFUSE, SkillId.LOOK_THERE, Tone.NEUTRAL),
                state(50, NpcMood.CONTENT, 80, Optional.empty(), false), true, scene);

        assertTrue(looking.contains("a creeper, about 12 blocks away"), looking);
        assertFalse(refusing.contains("creeper"), "an NPC who will not look has not seen it: " + refusing);
    }

    @Test
    void aSkillWeCannotRunYetIsAdmittedInCharacter() {
        String direction = DecisionDirection.describe(
                decision(Compliance.OBEY, SkillId.PROSPECT, Tone.NEUTRAL),
                state(50, NpcMood.CONTENT, 80, Optional.empty(), false), false);

        assertTrue(direction.contains("beyond you"), direction);
        assertFalse(direction.contains("setting off"), direction);
    }

    @Test
    void smallTalkIsNotDressedUpAsATask() {
        String direction = DecisionDirection.describe(
                decision(Compliance.OBEY, SkillId.NONE, Tone.NEUTRAL),
                state(30, NpcMood.CONTENT, 70, Optional.empty(), false), true);

        assertTrue(direction.contains("making conversation"), direction);
    }

    @Test
    void theSkillNameNeverAppearsForTheModelToCopy() {
        for (SkillId skill : SkillId.values()) {
            String direction = DecisionDirection.describe(
                    decision(Compliance.OBEY, skill, Tone.NEUTRAL),
                    state(40, NpcMood.CONTENT, 70, Optional.empty(), false), true);

            assertFalse(direction.contains(skill.name()), "leaked the protocol name: " + direction);
        }
    }

    private static DecisionResult decision(Compliance compliance, SkillId skill, Tone tone) {
        return new DecisionResult(
                new DecisionAnswer<>(compliance, Map.of(compliance, 1.0), 1.0),
                new DecisionAnswer<>(skill, Map.of(skill, 1.0), 1.0),
                new DecisionAnswer<>(tone, Map.of(tone, 1.0), 1.0));
    }

    private static NpcState state(int relationship, NpcMood mood, int energy, Optional<String> activity, boolean night) {
        return new NpcState("farmer", relationship, mood, energy, activity, NpcDisposition.NEUTRAL, night);
    }

    private static String agreed(SkillId skill, ServerAnswer answer) {
        return DecisionDirection.describe(decision(Compliance.OBEY, skill, Tone.NEUTRAL),
                state(70, NpcMood.HAPPY, 90, Optional.empty(), false), true, "", Optional.of(answer));
    }

    /** ADR 014: the reply is written from what the server did, not from what the NPC meant to do. */
    @Test
    void aStartedTaskReadsAsUnderWay() {
        String direction = agreed(SkillId.FOLLOW, ServerAnswer.started());

        assertTrue(direction.contains("setting off"), direction);
    }

    @Test
    void aTaskAlreadyDoneReadsAsDone() {
        String direction = agreed(SkillId.WAVE, ServerAnswer.done());

        assertTrue(direction.contains("have just"), direction);
        assertFalse(direction.contains("setting off"), direction);
    }

    /** She tried and could not: she says why, and never claims she is doing it. */
    @Test
    void aFailedTaskIsOwnedUpTo() {
        String direction = agreed(SkillId.BATH, ServerAnswer.failed("there is no shallow water nearby to bathe in"));

        assertTrue(direction.contains("there is no shallow water nearby"), direction);
        assertTrue(direction.contains("do not pretend"), direction);
        assertFalse(direction.contains("setting off"), direction);
    }

    /**
     * Play, 2026-09-25: told she had no home to take food from, she wrote "*reaching for a tin and placing
     * it before you* Here." A failure, a refusal and "beyond her" forbid acting it out, asterisks too.
     */
    @Test
    void whatDidNotHappenIsNotActedOut() {
        String failed = agreed(SkillId.GIVE_FOOD, ServerAnswer.failed(
                "you have no home of your own, and you do not take things from chests that are not yours"));
        String refused = DecisionDirection.describe(decision(Compliance.REFUSE, SkillId.CHOP, Tone.NEUTRAL),
                state(-60, NpcMood.MISERABLE, 10, Optional.empty(), false), true);

        assertTrue(failed.contains("handing anything over"), failed);
        assertTrue(refused.contains("do not act it out"), refused);
        // ADR 031: narration is no longer invited anywhere; a gesture is a tag, described in the reply rules.
        assertFalse(failed.contains("asterisk") || refused.contains("asterisk"), failed + " / " + refused);
        assertTrue(refused.contains("{shake-head}"), "a shake of the head is still hers: " + refused);
    }

    /**
     * The prompt drops a direction past its budget whole. The worst case: what failed since the last
     * turn in front (ConversationOrchestrator), then a hostile failure or refusal of the longest skill.
     */
    @Test
    void theLongestDirectionFitsItsBudget() {
        String reason = "you have no home of your own, and you do not take things from chests that are not yours";
        int longest = 0;
        for (SkillId skill : SkillId.values()) {
            String since = DecisionDirection.since(skill, ServerAnswer.failed(reason)) + " ";
            longest = Math.max(longest, (since + DecisionDirection.describe(decision(Compliance.OBEY, skill, Tone.HOSTILE),
                    state(70, NpcMood.HAPPY, 90, Optional.empty(), false), true, "", Optional.of(ServerAnswer.failed(reason))))
                    .length());
            longest = Math.max(longest, (since + DecisionDirection.describe(decision(Compliance.REFUSE, skill, Tone.HOSTILE),
                    state(-60, NpcMood.MISERABLE, 10, Optional.empty(), true), true)).length());
        }
        assertTrue(longest <= PromptBuilder.MAX_DIRECTION_LENGTH, "longest direction: " + longest);
    }

    /** No answer from the server in time: nothing is claimed either way. */
    @Test
    void noAnswerMakesNoClaim() {
        String direction = agreed(SkillId.COOK, ServerAnswer.noAnswer());

        assertTrue(direction.contains("do not say you have started"), direction);
        assertFalse(direction.contains("setting off"), direction);
    }

    /** What happened since she last spoke opens the next direction: she knows how it went. */
    @Test
    void whatHappenedSinceIsToldPlainly() {
        assertTrue(DecisionDirection.since(SkillId.COOK, ServerAnswer.failed("there is no furnace you can reach"))
                .contains("you had set off to cook"));
        assertTrue(DecisionDirection.since(SkillId.COOK, ServerAnswer.failed("there is no furnace you can reach"))
                .contains("there is no furnace you can reach"));
        assertTrue(DecisionDirection.since(SkillId.CHOP, ServerAnswer.done()).contains("you finished"));
    }

    /** ADR 025: "there were only 8 apples" is hers to say as she sets off, and how many she brought, later. */
    @Test
    void whatSheShouldKnowAboutATaskIsTold() {
        String started = agreed(SkillId.FETCH_ITEM, ServerAnswer.started("there are only 8 Apple to bring, not 12"));
        assertTrue(started.contains("setting off") && started.contains("only 8 Apple"), started);

        String since = DecisionDirection.since(SkillId.FETCH_ITEM, ServerAnswer.done("you brought the player 8 Apple"));
        assertTrue(since.contains("you finished") && since.contains("8 Apple"), since);
    }

    /** The longest fetch, a name of 64 characters both when she sets off and since: within budget. */
    @Test
    void theLongestFetchFitsItsBudget() {
        String name = "x".repeat(64);
        String since = DecisionDirection.since(SkillId.FETCH_ITEM, ServerAnswer.failed(
                "you looked in the bathroom and found no " + name + ", and you carry none")) + " ";
        String direction = since + DecisionDirection.describe(decision(Compliance.OBEY, SkillId.FETCH_ITEM, Tone.HOSTILE),
                state(70, NpcMood.HAPPY, 90, Optional.empty(), false), true, "",
                Optional.of(ServerAnswer.started("there are only 575 " + name + " to bring, not 576")));
        assertTrue(direction.length() <= PromptBuilder.MAX_DIRECTION_LENGTH, "fetch direction: " + direction.length());
    }

    /** Her hunger is hers to speak of, whatever was asked; said once, as the reason when it is one. */
    @Test
    void herHungerIsHersToSpeakOf() {
        NpcState hungry = new NpcState("villager", 70, NpcMood.CONTENT, 80, Optional.empty(), NpcDisposition.NEUTRAL,
                false, 4);
        String chatting = DecisionDirection.describe(decision(Compliance.OBEY, SkillId.NONE, Tone.WARM), hungry, true);
        assertTrue(chatting.contains("You are hungry."), chatting);

        String refusing = DecisionDirection.describe(decision(Compliance.REFUSE, SkillId.CHOP, Tone.WARM), hungry, true);
        assertTrue(refusing.contains("too hungry for hard work"), refusing);
        assertFalse(refusing.contains("You are hungry."), refusing);

        String fed = DecisionDirection.describe(decision(Compliance.OBEY, SkillId.NONE, Tone.WARM),
                state(70, NpcMood.CONTENT, 80, Optional.empty(), false), true);
        assertFalse(fed.contains("hungry"), fed);
    }
}
