package dev.lohrel.plasticmemories.decision;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lohrel.plasticmemories.npc.NpcExpression;
import java.util.Optional;
import org.junit.jupiter.api.Test;

final class ToneExpressionTest {
    @Test
    void warmSmilesAndHostileFrowns() {
        assertEquals(Optional.of(NpcExpression.HAPPY), Tone.WARM.expression());
        assertEquals(Optional.of(NpcExpression.ANGRY), Tone.HOSTILE.expression());
        assertEquals(Optional.empty(), Tone.NEUTRAL.expression());
        assertEquals(Optional.empty(), Tone.CURT.expression());
    }
}
