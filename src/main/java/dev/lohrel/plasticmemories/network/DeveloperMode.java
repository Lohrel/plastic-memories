package dev.lohrel.plasticmemories.network;

/**
 * Whether this player sees the mod's workings in chat: which skill started, how it ended, when the
 * NPC is thinking. Off by default, because a player should see the NPC do things, not read about
 * it. Per player, until the game closes: {@code /plasticmemories debug} turns it on for whoever types
 * it. Commands typed by the player report their outcome regardless (see {@link DirectRequests}).
 */
public final class DeveloperMode {
    private static volatile boolean enabled;

    private DeveloperMode() {
    }

    public static boolean enabled() {
        return enabled;
    }

    /** @return the new setting */
    public static boolean toggle() {
        enabled = !enabled;
        return enabled;
    }

    static void set(boolean value) {
        enabled = value;
    }
}
