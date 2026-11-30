package dev.lohrel.plasticmemories.npc;

import java.util.List;

/**
 * The clothing slots of an outfit (ADR 032 §2), in the order they are stacked, bottom first: a full
 * outfit is worn in the top's place, instead of top and bottom, and accessories always go over the rest.
 * Saved by name: never rename.
 */
public enum OutfitSlot {
    BOTTOM("bottom", List.of()),
    SHOES("shoes", List.of()),
    TOP("top", List.of()),
    FULL("clothes", AppearanceParts.FULL_OUTFITS),
    HAIR("hair", AppearanceParts.HAIR),
    HAT("hat", List.of()),
    ACCESSORY_1("accessory", List.of()),
    ACCESSORY_2("accessory", List.of()),
    ACCESSORY_3("accessory", List.of());

    /** The folder its built-in parts live in, under textures/npc/; also how the drawing editor names it. */
    public final String folder;
    /** The parts this build ships for it; any other slot takes drawn parts only. */
    public final List<String> builtIn;

    OutfitSlot(String folder, List<String> builtIn) {
        this.folder = folder;
        this.builtIn = builtIn;
    }
}
