package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.home.HomeOutlines;
import java.util.List;

/**
 * The latest home outlines from the server, for the client to draw while the deed is held. The packet handler
 * runs in common code and must not touch client classes, so it leaves them here (as NpcDangerInbox does).
 */
public final class HomeOutlinesInbox {
    private record Received(String dimension, List<HomeOutlines.Outline> outlines, long at) {
    }

    // One reference, so the outlines, their world and their time are always read together.
    private static volatile Received latest = new Received("", List.of(), 0);

    private HomeOutlinesInbox() {
    }

    static void received(String dimension, List<HomeOutlines.Outline> outlines, long nanos) {
        latest = new Received(dimension, List.copyOf(outlines), nanos);
    }

    /**
     * What to draw in this dimension: nothing once the server has stopped sending (the deed put away),
     * nor what was sent for another dimension or another world.
     */
    public static List<HomeOutlines.Outline> fresh(String dimension, long nanos, long maxAgeNanos) {
        Received received = latest;
        return received.dimension().equals(dimension) && nanos - received.at() <= maxAgeNanos
                ? received.outlines() : List.of();
    }

    /** On leaving a world: its homes are not drawn in the next. */
    public static void clear() {
        latest = new Received("", List.of(), 0);
    }
}
