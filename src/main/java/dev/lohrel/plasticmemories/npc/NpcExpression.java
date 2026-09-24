package dev.lohrel.plasticmemories.npc;

/**
 * What an NPC's face shows (ADR 019). Every expression but NEUTRAL has its own 8x8 face in the skin
 * layout's unused top row, at {@link #blockX()}. Sent by ordinal: only append.
 */
public enum NpcExpression {
    NEUTRAL(-1, false),
    CLOSED(0, false),
    HAPPY(24, true),
    // Sad comes from what happens to the NPC, not from a reply: no tone maps to it.
    SAD(32, false),
    ANGRY(56, true);

    private static final NpcExpression[] ALL = values();

    private final int blockX;
    private final boolean fromConversation;

    NpcExpression(int blockX, boolean fromConversation) {
        this.blockX = blockX;
        this.fromConversation = fromConversation;
    }

    /** Where this expression's face starts in the layout (y 0 to 7); -1 for NEUTRAL, the face itself. */
    public int blockX() {
        return blockX;
    }

    /** Whether a player's client may ask for it, from a reply's tone; closed eyes are the NPC's own. */
    public boolean fromConversation() {
        return fromConversation;
    }

    /** The expression for an ordinal from a packet; anything out of range is NEUTRAL. */
    public static NpcExpression byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < ALL.length ? ALL[ordinal] : NEUTRAL;
    }
}
