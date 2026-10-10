package dev.lohrel.plasticmemories.npc;

/**
 * Her experience (ADR 027 §1), counted as a player's: points earned, and the levels they make on the
 * game's own curve; at death she drops what a player would.
 */
public final class NpcExperience {
    /** A player drops at most this many points at death, whatever their level. */
    private static final int MOST_DROPPED = 100;

    private NpcExperience() {
    }

    /** Points from this level to the next, as Player.getXpNeededForNextLevel. */
    public static int neededForNext(int level) {
        if (level >= 30) {
            return 112 + (level - 30) * 9;
        }
        return level >= 15 ? 37 + (level - 15) * 5 : 7 + level * 2;
    }

    /** The level these many points make. */
    public static int levelOf(int points) {
        int level = 0;
        int left = points;
        while (left >= neededForNext(level)) {
            left -= neededForNext(level);
            level++;
        }
        return level;
    }

    /** What a player drops at death: seven points a level, at most a hundred. */
    public static int droppedAtDeath(int points) {
        return Math.min(levelOf(points) * 7, MOST_DROPPED);
    }
}
