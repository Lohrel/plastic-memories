package dev.lohrel.plasticmemories.server;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * How many drawn parts one player may fetch in one tick (ADR 018). Clients ask one per tick, but
 * packets sent a tick apart can arrive in the same one; a small budget absorbs that, and a flood from
 * a misbehaving client is still capped at a few parts (16 KB each) per tick.
 */
final class FetchBudget {
    private final int perTick;
    private final Map<UUID, long[]> used = new HashMap<>();

    FetchBudget(int perTick) {
        this.perTick = perTick;
    }

    boolean allow(UUID player, long gameTick) {
        long[] entry = used.computeIfAbsent(player, ignored -> new long[] {gameTick, 0});
        if (entry[0] != gameTick) {
            entry[0] = gameTick;
            entry[1] = 0;
        }
        if (entry[1] >= perTick) {
            return false;
        }
        entry[1]++;
        return true;
    }

    void forget(UUID player) {
        used.remove(player);
    }

    void clear() {
        used.clear();
    }
}
