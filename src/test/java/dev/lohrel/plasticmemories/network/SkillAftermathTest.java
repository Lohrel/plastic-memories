package dev.lohrel.plasticmemories.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** How a task asked for in conversation ended, kept for the NPC's next reply (ADR 014). */
final class SkillAftermathTest {
    @Test
    void aTaskThatEndsLaterIsToldOnTheNextTurn() {
        UUID npc = UUID.randomUUID();
        SkillAftermath.track(npc, 7001L, SkillId.COOK);

        SkillClientPayloadHandler.settle(new SkillResultPayload(npc, 7001L, SkillId.COOK, SkillResultCode.NO_FURNACE));

        SkillAftermath.Later later = SkillAftermath.take(npc).orElseThrow();
        assertEquals(SkillId.COOK, later.skill());
        assertEquals(SkillResultCode.NO_FURNACE, later.result());
        assertTrue(SkillAftermath.take(npc).isEmpty(), "told once");
    }

    /** The first answer goes to the reply waiting for it, not to the next turn. */
    @Test
    void theFirstAnswerIsNotKeptForLater() {
        UUID npc = UUID.randomUUID();
        SkillAftermath.track(npc, 7002L, SkillId.FOLLOW);
        PendingNpcRequests.SKILL_RESULTS.expect(npc, 7002L);

        SkillClientPayloadHandler.settle(new SkillResultPayload(npc, 7002L, SkillId.FOLLOW, SkillResultCode.STARTED));

        assertTrue(SkillAftermath.take(npc).isEmpty());
    }

    /** Requests nobody asked for in conversation (typed commands) are not told. */
    @Test
    void untrackedRequestsAreNotKept() {
        UUID npc = UUID.randomUUID();
        SkillClientPayloadHandler.settle(new SkillResultPayload(npc, 7003L, SkillId.CHOP, SkillResultCode.SUCCESS));

        assertTrue(SkillAftermath.take(npc).isEmpty());
    }

    @Test
    void theTrackedListIsBounded() {
        UUID npc = UUID.randomUUID();
        for (long id = 1; id <= SkillAftermath.MAX_TRACKED + 10; id++) {
            SkillAftermath.track(UUID.randomUUID(), 100_000 + id, SkillId.COOK);
        }
        assertTrue(SkillAftermath.tracked() <= SkillAftermath.MAX_TRACKED);
    }

    /**
     * A new request supersedes the tasks before it: when "stop" cancels the cooking, that cooking's
     * end is not news to tell alongside the stop.
     */
    @Test
    void aNewRequestForgetsWhatTheOldOnesWillSay() {
        UUID npc = UUID.randomUUID();
        SkillAftermath.track(npc, 7101L, SkillId.COOK);
        SkillAftermath.track(npc, 7102L, SkillId.STOP);
        PendingNpcRequests.SKILL_RESULTS.expect(npc, 7102L);

        // The server ends the cooking first, then answers the stop.
        SkillClientPayloadHandler.settle(new SkillResultPayload(npc, 7101L, SkillId.COOK, SkillResultCode.INTERRUPTED));
        SkillClientPayloadHandler.settle(new SkillResultPayload(npc, 7102L, SkillId.STOP, SkillResultCode.SUCCESS));

        assertTrue(SkillAftermath.take(npc).isEmpty());
    }

    /**
     * Chopping, asked to cook with no furnace about: the cooking never starts, the chopping carries
     * on, and how the chopping ends is still news (ADR 022).
     */
    @Test
    void aRequestThatDoesNotStartLeavesTheOldOnesNews() {
        UUID npc = UUID.randomUUID();
        SkillAftermath.track(npc, 7301L, SkillId.CHOP);
        SkillAftermath.track(npc, 7302L, SkillId.COOK);
        PendingNpcRequests.SKILL_RESULTS.expect(npc, 7302L);

        SkillClientPayloadHandler.settle(new SkillResultPayload(npc, 7302L, SkillId.COOK, SkillResultCode.NO_FURNACE));
        SkillClientPayloadHandler.settle(new SkillResultPayload(npc, 7301L, SkillId.CHOP, SkillResultCode.SUCCESS));

        assertEquals(new SkillAftermath.Later(SkillId.CHOP, SkillResultCode.SUCCESS), SkillAftermath.take(npc).orElseThrow());
    }

    /** "Look at that!" while she works takes nothing from her: the work's end is still news. */
    @Test
    void aGlanceSupersedesNothing() {
        UUID npc = UUID.randomUUID();
        SkillAftermath.track(npc, 7401L, SkillId.CHOP);
        SkillAftermath.track(npc, 7402L, SkillId.LOOK_THERE);
        PendingNpcRequests.SKILL_RESULTS.expect(npc, 7402L);

        SkillClientPayloadHandler.settle(new SkillResultPayload(npc, 7402L, SkillId.LOOK_THERE, SkillResultCode.SUCCESS));
        SkillClientPayloadHandler.settle(new SkillResultPayload(npc, 7401L, SkillId.CHOP, SkillResultCode.SUCCESS));

        assertEquals(SkillId.CHOP, SkillAftermath.take(npc).orElseThrow().skill());
    }

    /** A wave or a hug is over as it happens: its end is no news. */
    @Test
    void quickGesturesAreNotTracked() {
        UUID npc = UUID.randomUUID();
        SkillAftermath.track(npc, 7201L, SkillId.WAVE);

        SkillClientPayloadHandler.settle(new SkillResultPayload(npc, 7201L, SkillId.WAVE, SkillResultCode.SUCCESS));

        assertTrue(SkillAftermath.take(npc).isEmpty());
    }
}
