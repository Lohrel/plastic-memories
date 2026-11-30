package dev.lohrel.plasticmemories.npc;

import java.util.UUID;
import java.util.function.Predicate;

/**
 * Whether an NPC is doing something for someone right now. The task table sets the question's
 * answer once, so an NPC can stand its idle habits aside without knowing where tasks live.
 */
public final class NpcActivity {
    private static volatile Predicate<UUID> busy = npc -> false;
    private static volatile Predicate<UUID> running = npc -> false;

    private NpcActivity() {
    }

    public static void answeredBy(Predicate<UUID> check) {
        busy = check;
    }

    public static boolean busy(UUID npc) {
        return busy.test(npc);
    }

    /** Sets who may run (ADR 033 §1): her task's answer, so it ends with the task. */
    public static void runningAnsweredBy(Predicate<UUID> check) {
        running = check;
    }

    /** Whether what she is doing now is worth running for: told to hurry, or keeping up (ADR 033 §1). */
    public static boolean running(UUID npc) {
        return running.test(npc);
    }
}
