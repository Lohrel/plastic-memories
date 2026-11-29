package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** ADR 031: the tags her reply may end with, one each: ADR 024's thirty-three gestures. */
final class ReplyGestureTest {
    @Test
    void allSixFamiliesOfAdr024AffectionAndActivitiesIncluded() {
        assertEquals(33, ReplyGesture.values().length);
        // The owner, 2026-11-29: "the NPC should have the autonomy to start actions".
        for (String action : new String[] {"hug", "kiss", "hold-hands", "pat-head", "dance", "sing"}) {
            assertTrue(ReplyGesture.fromTag(action).isPresent(), action);
        }
    }

    /** A tag that is a skill starts it (when she is free and willing, ReplyAction); the others are her body only. */
    @Test
    void aTagThatIsASkillNamesIt() {
        assertEquals(Optional.of(SkillId.HUG), ReplyGesture.HUG.action());
        assertEquals(Optional.of(SkillId.KISS), ReplyGesture.KISS.action());
        assertEquals(Optional.of(SkillId.DANCE), ReplyGesture.DANCE.action());
        assertEquals(Optional.of(SkillId.WAVE), ReplyGesture.WAVE.action());
        assertEquals(Optional.of(SkillId.HOLD_HANDS), ReplyGesture.HOLD_HANDS.action());
        assertEquals(Optional.empty(), ReplyGesture.NOD.action());
        assertEquals(Optional.empty(), ReplyGesture.PAT_HEAD.action(), "no such skill yet");
    }

    @Test
    void aTagIsTheNameInLowerCaseWithHyphens() {
        assertEquals("shake-head", ReplyGesture.SHAKE_HEAD.tag());
        assertEquals(Optional.of(ReplyGesture.SHAKE_HEAD), ReplyGesture.fromTag("shake-head"));
        assertEquals(Optional.of(ReplyGesture.SHAKE_HEAD), ReplyGesture.fromTag(" Shake Head "));
        assertEquals(Optional.of(ReplyGesture.HANDS_ON_HIPS), ReplyGesture.fromTag("hands_on_hips"));
        assertEquals(Optional.empty(), ReplyGesture.fromTag("nods slowly"));
    }

    @Test
    void theListForThePromptNamesEveryTag() {
        String list = ReplyGesture.promptList();
        for (ReplyGesture gesture : ReplyGesture.values()) {
            assertTrue(list.contains("{" + gesture.tag() + "}"), gesture.name());
        }
    }
}
