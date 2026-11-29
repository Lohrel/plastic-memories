package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.npc.NpcDisposition;
import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.npc.ReplyGesture;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * ADR 031: a tag that is a skill starts it, as if she had been asked, but only when she is free and
 * willing. The server then checks it like any request.
 */
final class ReplyActionTest {
    private static NpcState state(int relationship, Optional<String> doing) {
        return new NpcState("", relationship, NpcMood.CONTENT, 80, doing, NpcDisposition.NEUTRAL, false);
    }

    private static final Optional<ServerAnswer> NOTHING_ASKED = Optional.empty();

    @Test
    void aFreeWillingNpcStartsWhatHerTagNames() {
        assertEquals(Optional.of(SkillId.HUG), ReplyAction.toStart(ReplyGesture.HUG, state(50, Optional.empty()), NOTHING_ASKED));
        assertEquals(Optional.of(SkillId.WAVE), ReplyAction.toStart(ReplyGesture.WAVE, state(0, Optional.empty()), NOTHING_ASKED));
    }

    @Test
    void aGestureThatIsNoSkillStartsNothing() {
        assertEquals(Optional.empty(), ReplyAction.toStart(ReplyGesture.NOD, state(50, Optional.empty()), NOTHING_ASKED));
        assertEquals(Optional.empty(), ReplyAction.toStart(ReplyGesture.PAT_HEAD, state(90, Optional.empty()), NOTHING_ASKED));
    }

    @Test
    void aSkillNotBuiltYetStartsNothing() {
        assertEquals(Optional.empty(), ReplyAction.toStart(ReplyGesture.HOLD_HANDS, state(90, Optional.empty()), NOTHING_ASKED));
    }

    /** A dance must not drop the cooking she just agreed to, nor the task she was already at. */
    @Test
    void aTagNeverReplacesHerTask() {
        assertEquals(Optional.empty(), ReplyAction.toStart(ReplyGesture.DANCE, state(50, Optional.of("cooking")), NOTHING_ASKED));
        assertEquals(Optional.empty(), ReplyAction.toStart(ReplyGesture.DANCE, state(50, Optional.empty()),
                Optional.of(ServerAnswer.started())));
    }

    /**
     * Review, 2026-11-29: anything asked of the server this turn rules her own action out. An answer that
     * came too late may still have started the task, and a hug just done would be done twice.
     */
    @Test
    void anythingAskedThisTurnRulesHerOwnActionOut() {
        for (ServerAnswer answer : new ServerAnswer[] {ServerAnswer.noAnswer(), ServerAnswer.done(""),
                ServerAnswer.failed("there is no furnace nearby")}) {
            assertEquals(Optional.empty(), ReplyAction.toStart(ReplyGesture.HUG, state(50, Optional.empty()),
                    Optional.of(answer)), answer.kind().name());
        }
    }

    /** Review, 2026-11-29: she is offered only the actions she could start now, so her words promise nothing else. */
    @Test
    void sheIsOfferedEveryGestureButOnlyTheActionsSheCouldStartNow() {
        java.util.List<ReplyGesture> offered = ReplyAction.offered(state(30, Optional.empty()), NOTHING_ASKED);
        assertTrue(offered.contains(ReplyGesture.NOD) && offered.contains(ReplyGesture.PAT_HEAD), offered.toString());
        assertTrue(offered.contains(ReplyGesture.HUG), "close enough for a hug");
        assertFalse(offered.contains(ReplyGesture.KISS), "not for a kiss");
        assertFalse(offered.contains(ReplyGesture.SING), "not built");
        assertFalse(ReplyAction.offered(state(90, Optional.of("cooking")), NOTHING_ASKED).contains(ReplyGesture.DANCE));
    }

    /** She is held to the same reasons as when asked (ADR 022): a kiss needs her to be close enough. */
    @Test
    void sheStartsOnlyWhatSheWouldAgreeTo() {
        assertEquals(Optional.empty(), ReplyAction.toStart(ReplyGesture.KISS, state(30, Optional.empty()), NOTHING_ASKED));
        assertEquals(Optional.of(SkillId.KISS), ReplyAction.toStart(ReplyGesture.KISS, state(80, Optional.empty()), NOTHING_ASKED));
    }
}
