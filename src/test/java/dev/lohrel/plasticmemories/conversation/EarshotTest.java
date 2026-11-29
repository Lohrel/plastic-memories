package dev.lohrel.plasticmemories.conversation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalDouble;
import org.junit.jupiter.api.Test;

final class EarshotTest {
    @Test
    void sheHearsWithinTheSameDistanceAConversationCanStartFrom() {
        assertTrue(Earshot.hears(OptionalDouble.of(31.9 * 31.9)));
        assertTrue(Earshot.hears(OptionalDouble.of(Earshot.RANGE * Earshot.RANGE)));
    }

    @Test
    void fartherAwaySheDoesNot() {
        assertFalse(Earshot.hears(OptionalDouble.of(32.1 * 32.1)));
    }

    /** Not loaded on this client at all: far away, or in another dimension. */
    @Test
    void anNpcThisClientCannotSeeIsOutOfEarshot() {
        assertFalse(Earshot.hears(OptionalDouble.empty()));
    }

    @Test
    void thePlayerIsToldWhoCannotHearThem() {
        assertEquals("You're too far from Felix to hear you.", Earshot.tooFar("Felix"));
    }
}
