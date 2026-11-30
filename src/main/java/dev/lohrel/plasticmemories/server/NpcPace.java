package dev.lohrel.plasticmemories.server;

/** How fast she goes about things (ADR 033 §1). */
final class NpcPace {
    /**
     * A player's walk (the numbers are in FollowPolicy): every task walks at it. Running is the game's
     * sprint on top, and only for a reason (PlasticNpc.sprintOrWalk).
     */
    static final double WALKING = 0.63;

    private NpcPace() {
    }
}
