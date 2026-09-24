package dev.lohrel.plasticmemories.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

final class SkillRequestGateTest {
    private static final UUID PLAYER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID NPC = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Test
    void acceptsOneValidCookRequest() {
        SkillRequestGate gate = new SkillRequestGate(40);

        assertEquals(SkillRequestDecision.ACCEPTED,
                gate.evaluate(PLAYER, NPC, 10L, 100L, validContext()));
    }

    @Test
    void rejectsReplayWithoutStartingAnotherCooldown() {
        SkillRequestGate gate = new SkillRequestGate(40);
        gate.evaluate(PLAYER, NPC, 10L, 100L, validContext());

        assertEquals(SkillRequestDecision.REPLAYED,
                gate.evaluate(PLAYER, NPC, 10L, 200L, validContext()));
    }

    @Test
    void replayCannotBeEvictedByNewRequestIds() {
        SkillRequestGate gate = new SkillRequestGate(0);
        gate.evaluate(PLAYER, NPC, 1L, 100L, validContext());
        for (long requestId = 2; requestId <= 200; requestId++) {
            gate.evaluate(PLAYER, NPC, requestId, requestId + 100, validContext());
        }

        assertEquals(SkillRequestDecision.REPLAYED,
                gate.evaluate(PLAYER, NPC, 1L, 1_000L, validContext()));
    }

    @Test
    void forgettingDisconnectedPlayerAllowsANewSequence() {
        SkillRequestGate gate = new SkillRequestGate(0);
        gate.evaluate(PLAYER, NPC, 10L, 100L, validContext());
        gate.forgetPlayer(PLAYER);

        assertEquals(SkillRequestDecision.ACCEPTED,
                gate.evaluate(PLAYER, UUID.randomUUID(), 1L, 200L, validContext()));
    }

    @Test
    void rejectsPlayerAndNpcCooldowns() {
        SkillRequestGate gate = new SkillRequestGate(40);
        gate.evaluate(PLAYER, NPC, 10L, 100L, validContext());

        assertEquals(SkillRequestDecision.RATE_LIMITED,
                gate.evaluate(PLAYER, UUID.randomUUID(), 11L, 120L, validContext()));
        assertEquals(SkillRequestDecision.NPC_BUSY,
                gate.evaluate(UUID.randomUUID(), NPC, 12L, 120L, validContext()));
    }

    @Test
    void rejectsUnsupportedDeadDistantAndBusyTargets() {
        SkillRequestGate gate = new SkillRequestGate(40);

        assertEquals(SkillRequestDecision.UNSUPPORTED_NPC,
                gate.evaluate(PLAYER, NPC, 1L, 100L, new SkillRequestContext(false, true, false, 1.0, false, false, 32.0)));
        assertEquals(SkillRequestDecision.INVALID_NPC,
                gate.evaluate(PLAYER, NPC, 2L, 100L, new SkillRequestContext(true, false, false, 1.0, false, false, 32.0)));
        assertEquals(SkillRequestDecision.OUT_OF_RANGE,
                gate.evaluate(PLAYER, NPC, 3L, 100L, new SkillRequestContext(true, true, false, 32.01 * 32.01, false, false, 32.0)));
        assertEquals(SkillRequestDecision.NPC_BUSY,
                gate.evaluate(PLAYER, NPC, 4L, 100L, new SkillRequestContext(true, true, true, 1.0, false, false, 32.0)));
    }

    /** "Stop" is how a player stops what they started, so it is answered while busy and at once. */
    @Test
    void stoppingIsAnsweredWhileBusyAndOnCooldown() {
        SkillRequestGate gate = new SkillRequestGate(40);
        gate.evaluate(PLAYER, NPC, 1L, 100L, validContext());

        assertEquals(SkillRequestDecision.NPC_BUSY,
                gate.evaluate(PLAYER, NPC, 2L, 110L, new SkillRequestContext(true, true, true, 1.0, false, false, 32.0)));
        assertEquals(SkillRequestDecision.ACCEPTED,
                gate.evaluate(PLAYER, NPC, 3L, 110L, new SkillRequestContext(true, true, true, 1.0, true, true, 32.0)));
    }

    /**
     * Replacing a walk with a hug skips the NPC being busy, not the player's own cooldown: every
     * replacement can start a search of the world, and a client could otherwise send one a tick.
     */
    @Test
    void replacingATaskStillWaitsForThePlayersCooldown() {
        SkillRequestGate gate = new SkillRequestGate(40);
        gate.evaluate(PLAYER, NPC, 1L, 100L, validContext());

        assertEquals(SkillRequestDecision.RATE_LIMITED,
                gate.evaluate(PLAYER, NPC, 2L, 110L, new SkillRequestContext(true, true, true, 1.0, true, false, 32.0)));
        assertEquals(SkillRequestDecision.ACCEPTED,
                gate.evaluate(PLAYER, NPC, 3L, 141L, new SkillRequestContext(true, true, true, 1.0, true, false, 32.0)));
    }

    /** Interrupting skips the queue, not the checks that keep a request honest. */
    @Test
    void interruptingStillObeysRangeIdentityAndReplay() {
        SkillRequestGate gate = new SkillRequestGate(40);

        assertEquals(SkillRequestDecision.OUT_OF_RANGE, gate.evaluate(PLAYER, NPC, 1L, 100L,
                new SkillRequestContext(true, true, false, 40.0 * 40.0, true, false, 32.0)));
        assertEquals(SkillRequestDecision.INVALID_NPC, gate.evaluate(PLAYER, NPC, 2L, 100L,
                new SkillRequestContext(true, false, false, 1.0, true, false, 32.0)));
        assertEquals(SkillRequestDecision.REPLAYED, gate.evaluate(PLAYER, NPC, 2L, 100L,
                new SkillRequestContext(true, true, false, 1.0, true, false, 32.0)));
    }

    private static SkillRequestContext validContext() {
        return new SkillRequestContext(true, true, false, 1.0, false, false, 32.0);
    }

    /** A request without a proper reach reaches nobody. */
    @Test
    void aMissingReachIsOutOfRange() {
        SkillRequestGate gate = new SkillRequestGate(40);
        assertEquals(SkillRequestDecision.OUT_OF_RANGE, gate.evaluate(PLAYER, NPC, 1L, 100L,
                new SkillRequestContext(true, true, false, 1.0, false, false, Double.NaN)));
        assertEquals(SkillRequestDecision.OUT_OF_RANGE, gate.evaluate(PLAYER, NPC, 2L, 100L,
                new SkillRequestContext(true, true, false, 0.0, false, false, 0.0)));
    }

    /** How far a request reaches is the request's own: "follow me" is heard farther off than a job. */
    @Test
    void eachRequestCarriesItsOwnReach() {
        SkillRequestGate gate = new SkillRequestGate(40);
        assertEquals(SkillRequestDecision.ACCEPTED, gate.evaluate(PLAYER, NPC, 1L, 100L,
                new SkillRequestContext(true, true, false, 50.0 * 50.0, false, false, 64.0)));
        assertEquals(SkillRequestDecision.OUT_OF_RANGE, gate.evaluate(PLAYER, UUID.randomUUID(), 2L, 200L,
                new SkillRequestContext(true, true, false, 50.0 * 50.0, false, false, 32.0)));
    }
}
