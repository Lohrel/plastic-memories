package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class ExpressionStateTest {
    @Test
    void anExpressionLastsItsTimeThenTheFaceRests() {
        ExpressionState state = new ExpressionState();
        state.show(NpcExpression.HAPPY, ExpressionState.Source.ACTIVITY, 100, 40);

        assertEquals(NpcExpression.HAPPY, state.current(139));
        assertEquals(NpcExpression.NEUTRAL, state.current(140));
    }

    /** A hug's closed eyes are not interrupted by a smile from the conversation. */
    @Test
    void anActivityWinsOverAConversation() {
        ExpressionState state = new ExpressionState();
        state.show(NpcExpression.CLOSED, ExpressionState.Source.ACTIVITY, 100, 80);
        state.show(NpcExpression.HAPPY, ExpressionState.Source.CONVERSATION, 110, 100);

        assertEquals(NpcExpression.CLOSED, state.current(150));
    }

    @Test
    void aConversationShowsWhenNothingElseDoes() {
        ExpressionState state = new ExpressionState();
        state.show(NpcExpression.CLOSED, ExpressionState.Source.ACTIVITY, 0, 10);
        state.show(NpcExpression.ANGRY, ExpressionState.Source.CONVERSATION, 20, 100);

        assertEquals(NpcExpression.ANGRY, state.current(30));
    }

    @Test
    void aNewActivityReplacesTheOldOne() {
        ExpressionState state = new ExpressionState();
        state.show(NpcExpression.HAPPY, ExpressionState.Source.ACTIVITY, 0, 100);
        state.show(NpcExpression.SAD, ExpressionState.Source.ACTIVITY, 10, 20);

        assertEquals(NpcExpression.SAD, state.current(15));
        assertEquals(NpcExpression.NEUTRAL, state.current(31));
    }

    /** Only what a reply's tone can show may come from a player; closed eyes are the NPC's own. */
    @Test
    void playersMayOnlyAskForConversationFaces() {
        assertEquals(true, NpcExpression.HAPPY.fromConversation());
        assertEquals(true, NpcExpression.ANGRY.fromConversation());
        assertEquals(false, NpcExpression.CLOSED.fromConversation());
        assertEquals(false, NpcExpression.SAD.fromConversation());
        assertEquals(false, NpcExpression.NEUTRAL.fromConversation());
    }

    /** A hug ending clears its closed eyes, but not a hurt that came during it. */
    @Test
    void endingAGestureClearsOnlyItsOwnFace() {
        ExpressionState state = new ExpressionState();
        state.show(NpcExpression.CLOSED, ExpressionState.Source.ACTIVITY, 0, 100);
        state.show(NpcExpression.ANGRY, ExpressionState.Source.CONVERSATION, 0, 200);
        state.end(NpcExpression.CLOSED, 50);
        assertEquals(NpcExpression.ANGRY, state.current(50));

        state.show(NpcExpression.SAD, ExpressionState.Source.ACTIVITY, 60, 60);
        state.end(NpcExpression.CLOSED, 70);
        assertEquals(NpcExpression.SAD, state.current(70));
    }

    @Test
    void anOrdinalFromAPacketIsAlwaysAnExpression() {
        assertEquals(NpcExpression.NEUTRAL, NpcExpression.byOrdinal(-1));
        assertEquals(NpcExpression.NEUTRAL, NpcExpression.byOrdinal(99));
        assertEquals(NpcExpression.ANGRY, NpcExpression.byOrdinal(NpcExpression.ANGRY.ordinal()));
    }
}
