package dev.lohrel.plasticmemories.npc;

import java.util.Objects;

/**
 * What the server tells a client about an NPC before a message: everything the decision engine
 * needs, plus whether COOK could actually succeed right now. Public information only; nothing here
 * reveals anything the player could not see by standing there and watching.
 */
public record NpcSnapshot(NpcState state, FoodAvailability foodAvailability) {
    public NpcSnapshot {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(foodAvailability, "foodAvailability");
    }

    /**
     * What this player may be told. A player who is too far away, or not allowed to ask this NPC for
     * anything, learns nothing about it: relationship, mood and chore are only for someone who could
     * walk up and watch (ADR 003).
     */
    public static NpcSnapshot visibleTo(boolean eligible, NpcState state, FoodAvailability foodAvailability) {
        return new NpcSnapshot(eligible ? state : unknown().state(), foodAvailability);
    }

    /** What a client assumes when the server does not answer in time. */
    public static NpcSnapshot unknown() {
        return new NpcSnapshot(
                new NpcState("", 0, NpcMood.NEUTRAL, 50, java.util.Optional.empty(), NpcDisposition.NEUTRAL, false),
                FoodAvailability.BUSY);
    }
}
