package dev.lohrel.plasticmemories.decision;

/** Whether the NPC goes along with what the player asked. */
public enum Compliance {
    /** Does it, and says so. */
    OBEY,
    /** Says no, in their own words. */
    REFUSE,
    /** Agrees, but not right now. */
    DELAY,
    /** Says nothing at all; no provider call is made. */
    IGNORE
}
