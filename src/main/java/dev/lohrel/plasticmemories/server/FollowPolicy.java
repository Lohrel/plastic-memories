package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.skill.SkillReach;

/**
 * How closely an NPC follows: near enough to feel like company, far enough not to shove the player
 * about, and a distance beyond which they have simply lost you.
 *
 * <p>And how fast. Someone walking beside you keeps your pace: they stroll when you stroll, hurry
 * when you run, and only break into a run of their own when they have fallen behind.
 */
final class FollowPolicy {
    /** Stop walking once this close: about one block of air between them. */
    private static final double COMFORTABLE_SQUARED = 2.0 * 2.0;
    /** Start walking again once this far behind. */
    private static final double TRAILING_SQUARED = 3.0 * 3.0;
    /** Past six blocks they have fallen behind, and run whatever the player is doing. */
    private static final double FALLEN_BEHIND_SQUARED = 6.0 * 6.0;
    /**
     * Further than this and following has failed: through a portal, teleported, or simply outrun. Well
     * past where she can be called along from, so a follow asked from there is not lost at once.
     */
    private static final double LOST_SQUARED = (SkillReach.FOLLOW + 16) * (SkillReach.FOLLOW + 16);

    /** The pace a villager's own brain uses for an errand, near enough a player's walk. */
    static final double WALKING = 0.6;
    static final double RUNNING = 0.9;
    static final double CREEPING = 0.35;

    /** What the player is doing with their feet, as far as the server can tell. */
    enum Gait {
        SNEAKING, WALKING, SPRINTING
    }

    private FollowPolicy() {
    }

    static boolean shouldCatchUp(double distanceSquared, boolean alreadyMoving) {
        return alreadyMoving ? distanceSquared > COMFORTABLE_SQUARED : distanceSquared > TRAILING_SQUARED;
    }

    static boolean lost(double distanceSquared) {
        return distanceSquared > LOST_SQUARED;
    }

    /** The speed to walk at: the player's own pace, unless the NPC has to catch up first. */
    static double speed(double distanceSquared, Gait gait) {
        if (distanceSquared > FALLEN_BEHIND_SQUARED) {
            return RUNNING;
        }
        return switch (gait) {
            case SNEAKING -> CREEPING;
            case WALKING -> WALKING;
            case SPRINTING -> RUNNING;
        };
    }
}
