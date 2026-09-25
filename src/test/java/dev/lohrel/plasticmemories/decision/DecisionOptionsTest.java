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
        List<SkillId> options = DecisionOptions.offer(SkillId.implemented());

        assertEquals(SkillId.implemented().size(), options.size(),
                "a beloved NPC can be asked for anything the mod can run: " + options);
        assertTrue(options.containsAll(SkillId.implemented()));
    }

    /** No English phrase list stands between a player and a skill; that made the mod monolingual. */
    @Test
    void theOfferDoesNotDependOnWhatWasSaid() {
        assertEquals(DecisionOptions.offer(SkillId.implemented()),
                DecisionOptions.offer(SkillId.implemented()));
    }

    @Test
    void neverOffersNothing() {
        List<SkillId> everything = java.util.Arrays.stream(SkillId.values())
                .filter(skill -> skill != SkillId.NONE)
                .toList();

        assertFalse(DecisionOptions.offer(everything).contains(SkillId.NONE),
                "NONE is added by the engine, not offered");
    }

    /**
     * Affection has to be earned, but a stranger asking for a kiss is still asking for one: it is
     * read as that, and refused as that (Willingness), never mistaken for something else.
     */
    @Test
    void aStrangersRequestForAffectionIsStillRead() {
        List<SkillId> options = DecisionOptions.offer(SkillId.implemented());

        assertTrue(options.contains(SkillId.KISS));
        assertTrue(options.contains(SkillId.HUG));
    }

    /** Only what the server said it could run: offering a skill that cannot start wastes a slot. */
    @Test
    void whatTheServerCannotRunIsNotOffered() {
        List<SkillId> possible = List.of(SkillId.FOLLOW, SkillId.WAIT, SkillId.WAVE);

        assertEquals(List.of(SkillId.FOLLOW, SkillId.WAIT, SkillId.WAVE),
                DecisionOptions.offer(possible));
    }

    /** The everyday skills keep their slots when something has to be dropped. */
    @Test
    void theEverydaySkillsOutrankTheRest() {
        List<SkillId> options = DecisionOptions.offer(SkillId.implemented());

        assertEquals(SkillId.GIVE_FOOD, options.getFirst());
        assertTrue(options.indexOf(SkillId.FOLLOW) < options.indexOf(SkillId.DANCE));
    }

    private static NpcState state(int relationship) {
        return new NpcState("farmer", relationship, NpcMood.CONTENT, 80,
                Optional.empty(), NpcDisposition.NEUTRAL, false);
    }
}
