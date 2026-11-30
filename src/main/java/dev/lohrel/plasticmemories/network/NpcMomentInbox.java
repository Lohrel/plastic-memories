package dev.lohrel.plasticmemories.network;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * Where a moment she speaks up about (ADR 036 §2) waits until the client picks it up on its own tick:
 * the packet handler runs in common code, which must not touch anything client-only. As NpcDangerInbox.
 */
public final class NpcMomentInbox {
    private static final int MAX_WAITING = 8;
    private static final Deque<NpcMomentPayload> WAITING = new ArrayDeque<>();

    private NpcMomentInbox() {
    }

    public static synchronized void record(NpcMomentPayload moment) {
        if (WAITING.size() >= MAX_WAITING) {
            WAITING.removeFirst();
        }
        WAITING.addLast(moment);
    }

    public static synchronized List<NpcMomentPayload> drain() {
        if (WAITING.isEmpty()) {
            return List.of();
        }
        List<NpcMomentPayload> moments = List.copyOf(WAITING);
        WAITING.clear();
        return moments;
    }

    public static synchronized void clear() {
        WAITING.clear();
    }
}
