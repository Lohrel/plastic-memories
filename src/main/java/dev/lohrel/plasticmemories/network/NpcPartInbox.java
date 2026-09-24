package dev.lohrel.plasticmemories.network;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Where drawn parts from the server wait until the client picks them up. The packet handler runs in
 * common code, which must not touch anything client-only (same shape as {@link NpcDangerInbox}).
 */
public final class NpcPartInbox {
    /** More than a screenful of NPCs can ask for between two ticks. */
    private static final int MAX_WAITING = 64;
    private static final Deque<NpcPartDataPayload> WAITING = new ArrayDeque<>();

    private NpcPartInbox() {
    }

    public static synchronized void record(NpcPartDataPayload part) {
        if (WAITING.size() >= MAX_WAITING) {
            WAITING.removeFirst();
        }
        WAITING.addLast(part);
    }

    public static synchronized List<NpcPartDataPayload> drain() {
        List<NpcPartDataPayload> parts = List.copyOf(WAITING);
        WAITING.clear();
        return parts;
    }

    public static synchronized void clear() {
        WAITING.clear();
    }
}
