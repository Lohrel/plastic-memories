package dev.lohrel.plasticmemories.home;

/**
 * The named parts of a home (ADR 021). Where she looks for things follows the area (ADR 025): food in
 * the kitchen, clothes in the bedroom. Saved by name: constants may be added but never renamed.
 */
public enum HomeArea {
    KITCHEN,
    STORAGE,
    BEDROOM,
    BATHROOM
}
