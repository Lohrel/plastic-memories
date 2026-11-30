package dev.lohrel.plasticmemories.npc;

/** The one-off animations a skill can ask an NPC for. Whether and how they play is up to the NPC. */
public enum NpcGesture {
    WAVE(false),
    /** Held until the task that asked for it ends, as a hug or a kiss is. */
    HUG(true),
    KISS(true),
    /** Hand to mouth, over and over, for as long as a meal lasts. */
    EAT(true),
    /** Changing clothes, three seconds (ADR 034 §1). */
    CHANGE(false),
    /** Face up under the water, hands over head and arms, for as long as the shower lasts (ADR 034 §3). */
    SHOWER(true);

    private final boolean held;

    NpcGesture(boolean held) {
        this.held = held;
    }

    public boolean held() {
        return held;
    }
}
