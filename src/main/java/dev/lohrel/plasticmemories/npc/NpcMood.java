package dev.lohrel.plasticmemories.npc;

/** How the NPC feels, on a scale the decision engine can weigh. Adapters map their own moods onto these. */
public enum NpcMood {
    MISERABLE(-100),
    ANNOYED(-50),
    NEUTRAL(0),
    CONTENT(50),
    HAPPY(100);

    private final int score;

    NpcMood(int score) {
        this.score = score;
    }

    /** -100 (miserable) to 100 (happy). */
    public int score() {
        return score;
    }

    public static NpcMood nearest(int score) {
        NpcMood closest = NEUTRAL;
        for (NpcMood mood : values()) {
            if (Math.abs(mood.score - score) < Math.abs(closest.score - score)) {
                closest = mood;
            }
        }
        return closest;
    }
}
