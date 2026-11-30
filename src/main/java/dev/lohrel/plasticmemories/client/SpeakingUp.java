package dev.lohrel.plasticmemories.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * When she may speak up about a moment (ADR 036 §2): at most once a minute for each NPC, in real time. A
 * moment she could not say then (the minute, a reply still pending, the owner out of earshot) is kept for
 * ten minutes and told the next time the owner talks to her.
 */
final class SpeakingUp {
    static final long QUIET_MILLIS = 60_000;
    static final long KEPT_MILLIS = 10 * 60_000;
    /** More than this and the oldest is let go: one meal of raw meat is news, a dozen is the same news. */
    private static final int MAX_KEPT = 4;

    private record Kept(String fact, long at) {
    }

    private final Map<UUID, Long> lastSpoke = new HashMap<>();
    private final Map<UUID, List<Kept>> kept = new HashMap<>();

    boolean mayNow(UUID npc, long now) {
        Long last = lastSpoke.get(npc);
        return last == null || now - last >= QUIET_MILLIS;
    }

    void spoke(UUID npc, long now) {
        lastSpoke.put(npc, now);
    }

    void keep(UUID npc, String fact, long now) {
        List<Kept> facts = kept.computeIfAbsent(npc, any -> new ArrayList<>());
        facts.add(new Kept(fact, now));
        while (facts.size() > MAX_KEPT) {
            facts.removeFirst();
        }
    }

    /** What she has not said yet and is still news, oldest first; taken, so it is told once. */
    List<String> take(UUID npc, long now) {
        List<Kept> facts = kept.remove(npc);
        if (facts == null) {
            return List.of();
        }
        return facts.stream().filter(fact -> now - fact.at() <= KEPT_MILLIS).map(Kept::fact).toList();
    }

    void clear() {
        lastSpoke.clear();
        kept.clear();
    }
}
