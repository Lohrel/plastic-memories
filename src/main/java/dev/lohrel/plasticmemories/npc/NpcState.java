package dev.lohrel.plasticmemories.npc;

import java.util.Objects;
import java.util.Optional;

/**
 * What an NPC is like right now, as this mod sees it. Everything a decision needs and nothing
 * mod-specific: the MCA adapter fills it in today, a native NPC will fill it in later.
 *
 * @param profession       free-form, e.g. "farmer"
 * @param relationship     -100 (hates the player) to 100 (devoted)
 * @param energy           0 (exhausted) to 100 (fresh)
 * @param currentActivity  what they are already doing, empty when idle
 * @param food             her food bar, a player's, 0 to 20 (ADR 027 §1); full for an NPC without one
 */
public record NpcState(
        String profession,
        int relationship,
        NpcMood mood,
        int energy,
        Optional<String> currentActivity,
        NpcDisposition disposition,
        boolean night,
        int food) {
    public NpcState {
        Objects.requireNonNull(profession, "profession");
        Objects.requireNonNull(mood, "mood");
        Objects.requireNonNull(currentActivity, "currentActivity");
        Objects.requireNonNull(disposition, "disposition");
        relationship = Math.clamp(relationship, -100, 100);
        energy = Math.clamp(energy, 0, 100);
        food = Math.clamp(food, 0, NpcFood.MAX_FOOD);
    }

    /** An NPC without a food bar (MCA's villagers): never hungry. */
    public NpcState(String profession, int relationship, NpcMood mood, int energy, Optional<String> currentActivity,
                    NpcDisposition disposition, boolean night) {
        this(profession, relationship, mood, energy, currentActivity, disposition, night, NpcFood.MAX_FOOD);
    }

    public boolean busy() {
        return currentActivity.isPresent();
    }

    /** Too hungry to sprint, as a player is: she feels it, and hard work can wait. */
    public boolean hungry() {
        return food <= NpcFood.HUNGRY_AT;
    }

    public boolean starving() {
        return food <= 0;
    }
}
