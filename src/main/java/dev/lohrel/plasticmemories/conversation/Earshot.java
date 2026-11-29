package dev.lohrel.plasticmemories.conversation;

import dev.lohrel.plasticmemories.skill.SkillReach;
import java.util.OptionalDouble;

/** How far she hears a private line: the distance a conversation can be started from, and most skills asked. */
public final class Earshot {
    /** One number for hearing, starting a conversation and asking for a job (owner's choice, 2026-11-28). */
    public static final double RANGE = SkillReach.USUAL;

    private Earshot() {
    }

    /** @param distanceSquared to her body, or empty when this client doesn't have her loaded at all */
    public static boolean hears(OptionalDouble distanceSquared) {
        return distanceSquared.isPresent() && distanceSquared.getAsDouble() <= RANGE * RANGE;
    }

    public static String tooFar(String name) {
        return "You're too far from " + name + " to hear you.";
    }
}
