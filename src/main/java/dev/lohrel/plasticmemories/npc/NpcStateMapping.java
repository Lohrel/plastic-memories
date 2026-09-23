package dev.lohrel.plasticmemories.npc;

import java.util.Locale;
import java.util.Set;

/**
 * Turns another mod's numbers into ours. Kept free of any MCA types so it can be tested on its own,
 * and so replacing MCA later means writing one new caller rather than touching this.
 */
public final class NpcStateMapping {
    /** Personalities that make an NPC readier to help, whatever today's mood is. */
    private static final Set<String> AGREEABLE = Set.of("friendly", "peaceful", "relaxed", "playful", "extroverted");
    private static final Set<String> DIFFICULT = Set.of("crabby", "gloomy", "greedy", "anxious", "sensitive", "odd");
    /** Each interaction tires an NPC of the player a little; this is where they are worn out. */
    private static final int EXHAUSTING_FATIGUE = 10;

    private NpcStateMapping() {
    }

    /** Scales a mood on the source mod's own range onto ours (-100 to 100). */
    public static NpcMood mood(int value, int maximum) {
        if (maximum <= 0) {
            return NpcMood.NEUTRAL;
        }
        return NpcMood.nearest(Math.clamp(value * 100 / maximum, -100, 100));
    }

    public static NpcDisposition disposition(String personality) {
        String name = personality == null ? "" : personality.toLowerCase(Locale.ROOT);
        if (AGREEABLE.contains(name)) {
            return NpcDisposition.AGREEABLE;
        }
        return DIFFICULT.contains(name) ? NpcDisposition.DIFFICULT : NpcDisposition.NEUTRAL;
    }

    /**
     * Energy is ours: no NPC mod tracks it. Until we simulate it properly, it is read from how much
     * the player has been pestering this NPC, whether they are already working, and the hour.
     */
    public static int energy(int interactionFatigue, boolean working, boolean night) {
        int energy = 100 - Math.clamp(interactionFatigue, 0, EXHAUSTING_FATIGUE) * 5;
        if (working) {
            energy -= 20;
        }
        if (night) {
            energy -= 30;
        }
        return Math.clamp(energy, 0, 100);
    }

    /** Hearts and similar scores vary by mod; ours is always -100 to 100. */
    public static int relationship(int hearts, int maximumHearts) {
        if (maximumHearts <= 0) {
            return 0;
        }
        return Math.clamp(hearts * 100 / maximumHearts, -100, 100);
    }
}
