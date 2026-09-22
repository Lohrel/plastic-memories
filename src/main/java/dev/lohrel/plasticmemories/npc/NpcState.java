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
 */
public record NpcState(
        String profession,
        int relationship,
        NpcMood mood,
        int energy,
        Optional<String> currentActivity,
        NpcDisposition disposition,
        boolean night) {
    public NpcState {
        Objects.requireNonNull(profession, "profession");
        Objects.requireNonNull(mood, "mood");
        Objects.requireNonNull(currentActivity, "currentActivity");
        Objects.requireNonNull(disposition, "disposition");
        relationship = Math.clamp(relationship, -100, 100);
        energy = Math.clamp(energy, 0, 100);
    }

    public boolean busy() {
        return currentActivity.isPresent();
    }
}
