package dev.lohrel.plasticmemories.npc;

/** Lasting temperament, as opposed to today's mood. Adapters map their own personality lists onto these. */
public enum NpcDisposition {
    AGREEABLE(0.35),
    NEUTRAL(0.0),
    DIFFICULT(-0.35);

    private final double willingness;

    NpcDisposition(double willingness) {
        this.willingness = willingness;
    }

    /** How much this temperament pushes towards helping, -1 to 1. */
    public double willingness() {
        return willingness;
    }
}
