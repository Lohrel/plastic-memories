package dev.lohrel.plasticmemories.decision;

/** How the reply should read. The dialogue model is told this; it never picks it (ADR 011). */
public enum Tone {
    WARM,
    NEUTRAL,
    CURT,
    HOSTILE
}
