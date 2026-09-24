package dev.lohrel.plasticmemories.server;

/** a task is cancelled if the NPC and player end up more than 80 blocks apart. */
final class TaskDistancePolicy {
    private static final double MAXIMUM_DISTANCE_SQUARED = 80.0 * 80.0;

    private TaskDistancePolicy() {
    }

    static boolean withinTaskRange(double distanceSquared) {
        return distanceSquared <= MAXIMUM_DISTANCE_SQUARED;
    }

    /** For a task that takes her farther away than that, such as fetching wood. */
    static boolean within(double distanceSquared, double range) {
        return distanceSquared <= range * range;
    }
}
