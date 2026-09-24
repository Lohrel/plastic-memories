package dev.lohrel.plasticmemories.npc;

import java.util.UUID;

/**
 * When an NPC's eyes are shut for a blink (ADR 019): three ticks, about every five seconds, with a
 * second rhythm laid over it for the odd quick double blink. Each NPC is offset by its id, so a crowd
 * does not blink in step. Worked out from the tick alone, so every client agrees without a packet.
 */
public final class Blinking {
    private static final int PERIOD = 97;
    private static final int SECOND_PERIOD = 223;
    private static final int SHUT = 3;

    private Blinking() {
    }

    public static boolean closed(UUID npc, long tick) {
        long mixed = (npc.getMostSignificantBits() ^ npc.getLeastSignificantBits()) * 0x9E3779B97F4A7C15L;
        long offset = mixed >>> 33;
        return Math.floorMod(tick + offset, PERIOD) < SHUT
                || Math.floorMod(tick + offset * 7, SECOND_PERIOD) < SHUT;
    }
}
