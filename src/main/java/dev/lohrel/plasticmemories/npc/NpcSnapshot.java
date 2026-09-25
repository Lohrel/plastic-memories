package dev.lohrel.plasticmemories.npc;

import java.util.Objects;

/**
 * What the server tells a client about an NPC before a message: everything the decision engine
 * needs, and what she carries and her home holds (ADR 025). The home's contents only for its people;
 * nothing else here reveals anything the player could not see by standing there and watching.
 */
public record NpcSnapshot(NpcState state, HomeContents home) {
    public NpcSnapshot {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(home, "home");
    }

    /**
     * What this player may be told. A player who is too far away, or not allowed to ask this NPC for
     * anything, learns nothing about it: relationship, mood and chore are only for someone who could
     * walk up and watch (ADR 003).
     */
    public static NpcSnapshot visibleTo(boolean eligible, NpcState state, HomeContents home) {
        return eligible ? new NpcSnapshot(state, home) : unknown();
    }

    /** What a client assumes when the server does not answer in time. */
    public static NpcSnapshot unknown() {
        return new NpcSnapshot(
                new NpcState("", 0, NpcMood.NEUTRAL, 50, java.util.Optional.empty(), NpcDisposition.NEUTRAL, false),
                HomeContents.unknown());
    }
}
