package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.npc.NpcDisposition;
import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

final class WillingnessTest {
    private static NpcState state(int relationship, NpcMood mood, int energy, boolean night) {
        return new NpcState("villager", relationship, mood, energy, Optional.empty(), NpcDisposition.NEUTRAL, night);
    }

    /** No dice: asked the same thing in the same state, she answers the same, and a friend says yes. */
    @Test
    void aFriendAlwaysAgrees() {
        NpcState friend = state(70, NpcMood.CONTENT, 80, true);
        for (SkillId skill : SkillId.values()) {
            if (skill != SkillId.NONE) {
                assertEquals(Compliance.OBEY, Willingness.of(friend, skill).choice(), skill.name());
                assertTrue(Willingness.reasons(friend, skill).isEmpty(), skill.name());
            }
        }
    }

    /** Asked for a kiss by someone she is not close to: refused, and she knows why. */
    @Test
    void aSkillTheRelationshipDoesNotAllowIsRefused() {
        NpcState acquaintance = state(30, NpcMood.CONTENT, 80, false);
        assertEquals(Compliance.REFUSE, Willingness.of(acquaintance, SkillId.KISS).choice());
        assertEquals(List.of("you are not close enough to this player for that"),
                Willingness.reasons(acquaintance, SkillId.KISS));
        assertEquals(Compliance.OBEY, Willingness.of(acquaintance, SkillId.HUG).choice());
    }

    @Test
    void someoneSheDislikesIsRefusedAndSomeoneSheHatesIgnored() {
        assertEquals(Compliance.REFUSE, Willingness.of(state(-60, NpcMood.CONTENT, 80, false), SkillId.FOLLOW).choice());
        assertEquals(Compliance.IGNORE, Willingness.of(state(-90, NpcMood.CONTENT, 80, false), SkillId.FOLLOW).choice());
    }

    /** "Stop" is always heard: a refused stop is a trap, whoever asks. */
    @Test
    void stoppingIsNeverRefused() {
        assertEquals(Compliance.OBEY, Willingness.of(state(-100, NpcMood.MISERABLE, 0, true), SkillId.STOP).choice());
    }

    /** Tired or in a foul mood, she turns down heavy work, not a walk or a hug. */
    @Test
    void heavyWorkWaitsForAFreshAndWillingNpc() {
        NpcState foul = state(70, NpcMood.ANNOYED, 80, false);
        assertEquals(Compliance.REFUSE, Willingness.of(foul, SkillId.CHOP).choice());
        assertEquals(List.of("you are in a foul mood"), Willingness.reasons(foul, SkillId.CHOP));
        assertEquals(Compliance.OBEY, Willingness.of(foul, SkillId.FOLLOW).choice());

        NpcState tired = state(70, NpcMood.CONTENT, 10, false);
        assertEquals(Compliance.REFUSE, Willingness.of(tired, SkillId.CHOP).choice());
        assertEquals(List.of("you are worn out"), Willingness.reasons(tired, SkillId.CHOP));
        assertEquals(Compliance.OBEY, Willingness.of(tired, SkillId.HUG).choice());
    }

    /** Too hungry to sprint, she leaves hard work for after a meal (ADR 027 §5); light things she still does. */
    @Test
    void aHungryNpcLeavesHardWorkForLater() {
        NpcState hungry = new NpcState("villager", 70, NpcMood.CONTENT, 80, Optional.empty(), NpcDisposition.NEUTRAL,
                false, 5);
        assertEquals(Compliance.REFUSE, Willingness.of(hungry, SkillId.CHOP).choice());
        assertEquals(List.of("you are too hungry for hard work"), Willingness.reasons(hungry, SkillId.CHOP));
        assertEquals(Compliance.OBEY, Willingness.of(hungry, SkillId.FOLLOW).choice());
        assertEquals(Compliance.OBEY, Willingness.of(hungry, SkillId.COOK).choice(), "cooking is how she would eat");

        NpcState starving = new NpcState("villager", 70, NpcMood.CONTENT, 80, Optional.empty(), NpcDisposition.NEUTRAL,
                false, 0);
        assertEquals(List.of("you are starving"), Willingness.reasons(starving, SkillId.CHOP));
        assertEquals(Compliance.OBEY, Willingness.of(state(70, NpcMood.CONTENT, 80, false), SkillId.CHOP).choice(),
                "an NPC without a food bar is never hungry");
    }
}
