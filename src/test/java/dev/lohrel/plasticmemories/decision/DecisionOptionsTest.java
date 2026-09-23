package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.npc.NpcDisposition;
import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The engine answers over the options it is given, so what is left out cannot be asked for. */
final class DecisionOptionsTest {
    @Test
    void everySkillTheNpcCouldDoIsOffered() {
        List<SkillId> options = DecisionOptions.offer(state(100), SkillId.implemented());

        assertEquals(SkillId.implemented().size(), options.size(),
                "a beloved NPC can be asked for anything the mod can run: " + options);
        assertTrue(options.containsAll(SkillId.implemented()));
    }

    /** No English phrase list stands between a player and a skill; that made the mod monolingual. */
    @Test
    void theOfferDoesNotDependOnWhatWasSaid() {
        assertEquals(DecisionOptions.offer(state(100), SkillId.implemented()),
                DecisionOptions.offer(state(100), SkillId.implemented()));
    }

    @Test
    void neverOffersMoreThanTheEngineHasRoomFor() {
        List<SkillId> everything = java.util.Arrays.stream(SkillId.values())
                .filter(skill -> skill != SkillId.NONE)
                .toList();

        assertTrue(DecisionOptions.offer(state(100), everything).size() <= DecisionOptions.MAX_OPTIONS);
        assertFalse(DecisionOptions.offer(state(100), everything).contains(SkillId.NONE),
                "NONE is added by the engine, not offered");
    }

    /** Affection has to be earned: a stranger asking for a kiss is not asking for anything. */
    @Test
    void aStrangerIsNeverOfferedAffection() {
        List<SkillId> options = DecisionOptions.offer(state(0), SkillId.implemented());

        assertFalse(options.contains(SkillId.KISS));
        assertFalse(options.contains(SkillId.HUG));
        assertTrue(options.contains(SkillId.GIVE_FOOD), "work is not affection");
    }

    /** Only what the server said it could run: offering a skill that cannot start wastes a slot. */
    @Test
    void whatTheServerCannotRunIsNotOffered() {
        List<SkillId> possible = List.of(SkillId.FOLLOW, SkillId.WAIT, SkillId.WAVE);

        assertEquals(List.of(SkillId.FOLLOW, SkillId.WAIT, SkillId.WAVE),
                DecisionOptions.offer(state(80), possible));
    }

    /** The everyday skills keep their slots when something has to be dropped. */
    @Test
    void theEverydaySkillsOutrankTheRest() {
        List<SkillId> options = DecisionOptions.offer(state(100), SkillId.implemented());

        assertEquals(SkillId.GIVE_FOOD, options.getFirst());
        assertTrue(options.indexOf(SkillId.FOLLOW) < options.indexOf(SkillId.DANCE));
    }

    private static NpcState state(int relationship) {
        return new NpcState("farmer", relationship, NpcMood.CONTENT, 80,
                Optional.empty(), NpcDisposition.NEUTRAL, false);
    }
}
