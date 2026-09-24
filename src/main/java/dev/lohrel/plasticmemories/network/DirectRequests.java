package dev.lohrel.plasticmemories.network;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Skill requests the player typed as a command rather than said in conversation. Their outcome is
 * always shown: someone who types "/plasticmemories do bath" is waiting for an answer, even with
 * developer messages off.
 */
public final class DirectRequests {
    /** Enough for any burst of commands; the oldest are forgotten first. */
    private static final int LIMIT = 32;
    private static final Deque<Long> PENDING = new ArrayDeque<>();

    private DirectRequests() {
    }

    public static synchronized void remember(long requestId) {
        if (PENDING.size() >= LIMIT) {
            PENDING.removeFirst();
        }
        PENDING.addLast(requestId);
    }

    /** Whether this result answers a command, forgetting it once the request has ended. */
    static synchronized boolean answers(long requestId, SkillResultCode result) {
        if (!PENDING.contains(requestId)) {
            return false;
        }
        if (result != SkillResultCode.STARTED) {
            PENDING.remove(requestId);
        }
        return true;
    }

    static synchronized void clear() {
        PENDING.clear();
    }
}
