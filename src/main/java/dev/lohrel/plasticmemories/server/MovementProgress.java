package dev.lohrel.plasticmemories.server;

/**
 * Whether an NPC walking somewhere is actually getting anywhere. Pathfinding failures are rarely
 * clean: more often the NPC shuffles against a fence post or a doorway and never arrives, so a task
 * needs to notice the lack of progress rather than wait for an error that never comes.
 */
final class MovementProgress {
    /** Below this, the NPC has shuffled rather than travelled. */
    private static final double PROGRESS_DISTANCE_SQUARED = 0.5 * 0.5;

    private final int noProgressTicks;
    private double x;
    private double y;
    private double z;
    private boolean started;
    private long lastProgressTick;

    MovementProgress(int noProgressTicks) {
        if (noProgressTicks <= 0) {
            throw new IllegalArgumentException("Give the NPC some time to move");
        }
        this.noProgressTicks = noProgressTicks;
    }

    void record(double x, double y, double z, long gameTime) {
        double moved = (x - this.x) * (x - this.x) + (y - this.y) * (y - this.y) + (z - this.z) * (z - this.z);
        if (!started || moved > PROGRESS_DISTANCE_SQUARED) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.started = true;
            this.lastProgressTick = gameTime;
        }
    }

    boolean stuck(long gameTime) {
        return started && gameTime - lastProgressTick > noProgressTicks;
    }

    /** Starts the clock again, for a task moving on to a new target. */
    void reset(long gameTime) {
        started = false;
        lastProgressTick = gameTime;
    }
}
