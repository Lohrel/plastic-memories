package dev.lohrel.plasticmemories.server;

/**
 * How closely an NPC follows: near enough to feel like company, far enough not to shove the player
 * about, and a distance beyond which they have simply lost you.
 */
final class FollowPolicy {
    /** Stop walking once this close. */
    private static final double COMFORTABLE_SQUARED = 3.0 * 3.0;
    /** Start walking again once this far behind. */
    private static final double TRAILING_SQUARED = 5.0 * 5.0;
    /** Further than this and following has failed: through a portal, teleported, or simply outrun. */
    private static final double LOST_SQUARED = 48.0 * 48.0;

    private FollowPolicy() {
    }

    static boolean shouldCatchUp(double distanceSquared, boolean alreadyMoving) {
        return alreadyMoving ? distanceSquared > COMFORTABLE_SQUARED : distanceSquared > TRAILING_SQUARED;
    }

    static boolean lost(double distanceSquared) {
        return distanceSquared > LOST_SQUARED;
    }
}
