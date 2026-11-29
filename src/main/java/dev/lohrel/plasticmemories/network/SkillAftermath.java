package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.skill.Fetching;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * How a task asked for in conversation turned out after the reply that started it (ADR 014): a path
 * blocked halfway, no food at the chest after all, or the task done. Kept for the NPC's next reply,
 * so she knows how it went instead of carrying on as if nothing happened. Client-side; told once.
 */
public final class SkillAftermath {
    /** Far more requests than a conversation has open at once. */
    static final int MAX_TRACKED = 64;

    /**
     * How a task ended, for one NPC.
     *
     * @param amount   for a fetch, how many she brought; else 0
     * @param fetching for a fetch, what she went for (ADR 025)
     */
    public record Later(SkillId skill, SkillResultCode result, int amount, Optional<Fetching> fetching) {
    }

    private record Asked(UUID npc, SkillId skill, Optional<Fetching> fetching) {
    }

    /** News waiting to be told, and the request it came from (ids only ever grow). */
    private record News(long requestId, Later later) {
    }

    private static final Map<Long, Asked> TRACKED = new LinkedHashMap<>();
    private static final Map<UUID, News> WAITING = new LinkedHashMap<>();

    private SkillAftermath() {
    }

    /**
     * A request sent from a conversation: how it ends is worth telling her. Quick gestures and
     * glances, over as they happen and taking her from nothing, are not tracked at all.
     */
    public static synchronized void track(UUID npc, long requestId, SkillId skill) {
        track(npc, requestId, skill, Optional.empty());
    }

    /** @param fetching for a fetch, what she went for, so its end can say what she brought */
    public static synchronized void track(UUID npc, long requestId, SkillId skill, Optional<Fetching> fetching) {
        if (skill.social() || skill.glance()) {
            return;
        }
        TRACKED.put(requestId, new Asked(npc, skill, fetching));
        while (TRACKED.size() > MAX_TRACKED) {
            TRACKED.remove(TRACKED.keySet().iterator().next());
        }
    }

    /**
     * A skill her own reply started (ADR 031), tracked even when it is a quick one: her line already said
     * she would, so if it fails she has to hear of it, or she believes she did it.
     */
    public static synchronized void trackOwn(UUID npc, long requestId, SkillId skill) {
        TRACKED.put(requestId, new Asked(npc, skill, Optional.empty()));
        while (TRACKED.size() > MAX_TRACKED) {
            TRACKED.remove(TRACKED.keySet().iterator().next());
        }
    }

    /**
     * A request's first answer. Started or done, it took over from the ones before it for this NPC:
     * whatever it replaced (the cooking a "stop" ends) is not news. Refused, it took over nothing,
     * and the task before it carries on, still worth hearing about.
     */
    static synchronized void answered(UUID npc, long requestId, SkillResultCode result) {
        if (!TRACKED.containsKey(requestId)) {
            // A glance or a gesture: not news itself, and it supersedes nothing that was.
            return;
        }
        if (result == SkillResultCode.STARTED || result == SkillResultCode.SUCCESS) {
            TRACKED.entrySet().removeIf(entry -> entry.getValue().npc().equals(npc) && entry.getKey() < requestId);
            WAITING.entrySet().removeIf(entry -> entry.getKey().equals(npc) && entry.getValue().requestId() < requestId);
        }
        if (result != SkillResultCode.STARTED) {
            // Its outcome is told in the reply waiting for it.
            TRACKED.remove(requestId);
        }
    }

    /** A result after the first answer (nobody was waiting for it): kept if the request was tracked. */
    static synchronized void record(UUID npc, long requestId, SkillResultCode result, int amount) {
        Asked asked = TRACKED.get(requestId);
        if (asked == null || !asked.npc().equals(npc) || result == SkillResultCode.STARTED) {
            return;
        }
        TRACKED.remove(requestId);
        WAITING.put(npc, new News(requestId, new Later(asked.skill(), result, amount, asked.fetching())));
        while (WAITING.size() > MAX_TRACKED) {
            WAITING.remove(WAITING.keySet().iterator().next());
        }
    }

    /** The latest news for this NPC, once. */
    public static synchronized Optional<Later> take(UUID npc) {
        return Optional.ofNullable(WAITING.remove(npc)).map(News::later);
    }

    static synchronized int tracked() {
        return TRACKED.size();
    }

    /** On leaving a world: nothing from it is news in the next. */
    public static synchronized void clear() {
        TRACKED.clear();
        WAITING.clear();
    }
}
