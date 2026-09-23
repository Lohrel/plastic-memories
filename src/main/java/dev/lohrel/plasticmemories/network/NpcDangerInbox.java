package dev.lohrel.plasticmemories.network;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;

/**
 * Where "something is hunting this NPC" waits until the client picks it up.
 *
 * <p>The packet handler runs in common code, which must not touch anything client-only, so it drops
 * the news here and the client reads it on its own tick. Same shape as {@link PendingNpcRequests}.
 */
public final class NpcDangerInbox {
    /** A raid can generate these faster than anyone can read them; the oldest are worth least. */
    private static final int MAX_WAITING = 8;

    private static final Deque<Alarm> WAITING = new ArrayDeque<>();

    /** @param attacker the kind of thing hunting them, as a registry id */
    public record Alarm(UUID npcId, ResourceLocation attacker) {
    }

    private NpcDangerInbox() {
    }

    public static synchronized void record(UUID npcId, ResourceLocation attacker) {
        if (WAITING.size() >= MAX_WAITING) {
            WAITING.removeFirst();
        }
        WAITING.addLast(new Alarm(npcId, attacker));
    }

    /** Takes everything waiting; the caller decides which, if any, is worth reacting to. */
    public static synchronized List<Alarm> drain() {
        if (WAITING.isEmpty()) {
            return List.of();
        }
        List<Alarm> alarms = List.copyOf(WAITING);
        WAITING.clear();
        return alarms;
    }

    public static synchronized void clear() {
        WAITING.clear();
    }
}
