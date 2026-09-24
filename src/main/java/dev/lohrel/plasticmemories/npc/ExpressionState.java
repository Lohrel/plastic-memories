package dev.lohrel.plasticmemories.npc;

/**
 * Which expression an NPC shows, on the server (ADR 019): one from what it is doing and one from a
 * conversation, each until its time runs out. What it does wins; with neither, the face rests.
 */
public final class ExpressionState {
    public enum Source { ACTIVITY, CONVERSATION }

    private NpcExpression activity = NpcExpression.NEUTRAL;
    private long activityUntil;
    private NpcExpression conversation = NpcExpression.NEUTRAL;
    private long conversationUntil;

    public void show(NpcExpression expression, Source source, long now, int ticks) {
        if (source == Source.ACTIVITY) {
            activity = expression;
            activityUntil = now + ticks;
        } else {
            conversation = expression;
            conversationUntil = now + ticks;
        }
    }

    /** Ends the activity's face early, if it is still this one: a hug ending, not a hurt during it. */
    public void end(NpcExpression expected, long now) {
        if (activity == expected && now < activityUntil) {
            activityUntil = now;
        }
    }

    public NpcExpression current(long now) {
        if (now < activityUntil) {
            return activity;
        }
        if (now < conversationUntil) {
            return conversation;
        }
        return NpcExpression.NEUTRAL;
    }
}
