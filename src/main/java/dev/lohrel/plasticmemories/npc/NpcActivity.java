package dev.lohrel.plasticmemories.npc;

import java.util.UUID;
import java.util.function.Predicate;

/**
 * Whether an NPC is doing something for someone right now. The task table sets the question's
 * answer once, so an NPC can stand its idle habits aside without knowing where tasks live.
 */
public final class NpcActivity {
    private static volatile Predicate<UUID> busy = npc -> false;

    private NpcActivity() {
    }

    public static void answeredBy(Predicate<UUID> check) {
        busy = check;
    }

    public static boolean busy(UUID npc) {
        return busy.test(npc);
    }
}
