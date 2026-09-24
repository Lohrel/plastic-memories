package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.npc.NpcDisposition;
import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcState;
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

    @Test
    void refusingExplainsItselfFromTheState() {
        String direction = DecisionDirection.describe(
                decision(Compliance.REFUSE, SkillId.CHOP, Tone.HOSTILE),
                state(-60, NpcMood.MISERABLE, 20, Optional.of("HARVEST"), true), true);

        assertTrue(direction.contains("refusing"), direction);
        assertTrue(direction.contains("you dislike this player"), direction);
        assertTrue(direction.contains("foul mood"), direction);
        assertTrue(direction.contains("worn out"), direction);
        assertTrue(direction.contains("harvesting"), direction);
        assertTrue(direction.contains("dark"), direction);
        assertTrue(direction.contains("hostility"), direction);
    }

    /** "Look at that!" only works if the NPC is told what "that" is. */
    @Test
    void anNpcWhoLooksIsToldWhatTheySee() {
        String scene = "The player is pointing at a creeper, about 12 blocks away.";
        String looking = DecisionDirection.describe(
                decision(Compliance.OBEY, SkillId.LOOK_THERE, Tone.NEUTRAL),
                state(50, NpcMood.CONTENT, 80, Optional.empty(), false), true, "", scene);
        String refusing = DecisionDirection.describe(
                decision(Compliance.REFUSE, SkillId.LOOK_THERE, Tone.NEUTRAL),
                state(50, NpcMood.CONTENT, 80, Optional.empty(), false), true, "", scene);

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

    /** An NPC with nothing to cook says so; it must not chat past a direct request. */
    @Test
    void somethingTheNpcCannotDoRightNowIsAdmitted() {
        String direction = DecisionDirection.describe(
                decision(Compliance.OBEY, SkillId.COOK, Tone.NEUTRAL),
                state(40, NpcMood.CONTENT, 80, Optional.empty(), false), true,
                "you have no food, and there is nothing nearby to fetch");

        assertTrue(direction.contains("cannot right now"), direction);
        assertTrue(direction.contains("no food"), direction);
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
                state(70, NpcMood.HAPPY, 90, Optional.empty(), false), true, "", "", Optional.of(answer));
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
}
