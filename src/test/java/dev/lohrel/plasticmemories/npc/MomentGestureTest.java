package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/** ADR 031: the gestures her reply may end with, one tag each, from ADR 024's four moment families. */
final class MomentGestureTest {
    @Test
    void theFourMomentFamiliesOfAdr024AndNothingThatStartsATask() {
        assertEquals(27, MomentGesture.values().length);
        // Affection and activities stay requests read from the player's line (ADR 011): the reply never starts a task.
        for (String task : new String[] {"hug", "kiss", "hold-hands", "pat-head", "dance", "sing"}) {
            assertEquals(Optional.empty(), MomentGesture.fromTag(task), task);
        }
    }

    @Test
    void aTagIsTheNameInLowerCaseWithHyphens() {
        assertEquals("shake-head", MomentGesture.SHAKE_HEAD.tag());
        assertEquals(Optional.of(MomentGesture.SHAKE_HEAD), MomentGesture.fromTag("shake-head"));
        assertEquals(Optional.of(MomentGesture.SHAKE_HEAD), MomentGesture.fromTag(" Shake Head "));
        assertEquals(Optional.of(MomentGesture.HANDS_ON_HIPS), MomentGesture.fromTag("hands_on_hips"));
        assertEquals(Optional.empty(), MomentGesture.fromTag("nods slowly"));
    }

    @Test
    void theListForThePromptNamesEveryTag() {
        String list = MomentGesture.promptList();
        for (MomentGesture gesture : MomentGesture.values()) {
            assertTrue(list.contains("{" + gesture.tag() + "}"), gesture.name());
        }
    }
}
