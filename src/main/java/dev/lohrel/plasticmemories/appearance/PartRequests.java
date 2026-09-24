package dev.lohrel.plasticmemories.appearance;

import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Which drawn parts to ask the server for, and when (ADR 018). Wanted parts wait in line and go out
 * one per tick; an unanswered one is asked for again after a while, a few times at most; one the
 * world does not have is not asked for again for some minutes. Only parts that were asked about are
 * affected by answers.
 */
public final class PartRequests {
    public static final long RETRY_NANOS = 5_000_000_000L;
    public static final int MAX_TRIES = 5;
    /** More parts than any crowd of NPCs wears; stops a flood of names from growing without end. */
    public static final int MAX_TRACKED = 1024;
    /** A part given up on is tried again after this long: the world may have it by then. */
    public static final long GIVE_UP_NANOS = 300_000_000_000L;

    private record Sent(long at, int tries) {
    }

    private final Set<String> waiting = new LinkedHashSet<>();
    private final Map<String, Sent> sent = new HashMap<>();
    /** Parts given up on, and when. */
    private final Map<String, Long> gaveUp = new HashMap<>();

    public void want(String id, long now) {
        gaveUp.values().removeIf(when -> now - when >= GIVE_UP_NANOS);
        if (gaveUp.containsKey(id) || waiting.contains(id)) {
            return;
        }
        Sent before = sent.get(id);
        if (before != null && now - before.at() < RETRY_NANOS) {
            return;
        }
        if (waiting.size() + sent.size() + gaveUp.size() >= MAX_TRACKED && before == null) {
            return;
        }
        waiting.add(id);
    }

    /** The part to ask for now, or null if none is waiting. */
    public String next(long now) {
        Iterator<String> first = waiting.iterator();
        if (!first.hasNext()) {
            return null;
        }
        String id = first.next();
        first.remove();
        Sent before = sent.get(id);
        int tries = before == null ? 1 : before.tries() + 1;
        if (tries >= MAX_TRIES) {
            sent.remove(id);
            gaveUp.put(id, now);
        } else {
            sent.put(id, new Sent(now, tries));
        }
        return id;
    }

    public void arrived(String id) {
        sent.remove(id);
        gaveUp.remove(id);
        waiting.remove(id);
    }

    /** The server says the world does not have it. */
    public void absent(String id) {
        Sent asked = sent.remove(id);
        if (asked != null) {
            gaveUp.put(id, asked.at());
        }
    }

    /** On leaving a world: another world may have what this one lacked. */
    public void clear() {
        waiting.clear();
        sent.clear();
        gaveUp.clear();
    }
}
