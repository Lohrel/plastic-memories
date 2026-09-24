package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.npc.NpcExpression;
import org.junit.jupiter.api.Test;

final class NpcExpressionServerPayloadHandlerTest {
    private static final double NEAR = 4.0;

    @Test
    void aReplysFaceIsShownForAPlayerTalkingNearby() {
        assertTrue(NpcExpressionServerPayloadHandler.accepts(true, NEAR, NpcExpression.HAPPY));
    }

    /** Only our NPC, only close by, and only the faces a reply can have. */
    @Test
    void anythingElseIsIgnored() {
        assertFalse(NpcExpressionServerPayloadHandler.accepts(false, NEAR, NpcExpression.HAPPY));
        assertFalse(NpcExpressionServerPayloadHandler.accepts(true, ServerNpcs.INTERACTION_RANGE_SQUARED + 1,
                NpcExpression.HAPPY));
        assertFalse(NpcExpressionServerPayloadHandler.accepts(true, NEAR, NpcExpression.CLOSED));
        assertFalse(NpcExpressionServerPayloadHandler.accepts(true, NEAR, NpcExpression.NEUTRAL));
    }
}
