package dev.lohrel.plasticmemories.entity;

import dev.lohrel.plasticmemories.npc.Occasion;

/**
 * Which outfit an NPC wears right now (ADR 032 §3), worked out on the server each tick and sent to
 * every player, so all of them see the same: the bath, then sleep, then deep water, else everyday.
 */
final class OutfitOccasion {
    /** Three seconds: walking along a shore, in and out of deep water, does not flicker between outfits. */
    static final int SWIM_HOLD_TICKS = 60;

    private int swimLeft;

    Occasion next(boolean bathing, boolean sleeping, boolean deepWater) {
        if (bathing || sleeping) {
            swimLeft = 0;
            return bathing ? Occasion.BATHWEAR : Occasion.SLEEPWEAR;
        }
        if (deepWater) {
            swimLeft = SWIM_HOLD_TICKS;
        }
        if (swimLeft > 0) {
            swimLeft--;
            return Occasion.SWIMWEAR;
        }
        return Occasion.EVERYDAY;
    }
}
