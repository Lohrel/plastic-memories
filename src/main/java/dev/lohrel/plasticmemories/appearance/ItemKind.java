package dev.lohrel.plasticmemories.appearance;

import dev.lohrel.plasticmemories.npc.OutfitSlot;
import java.util.Optional;

/**
 * What a wardrobe item is for (ADR 032 §5): a body part, or what one outfit slot holds. Each kind has
 * its folder under config/plastic_memories/appearance/, the same name its layers have in a look.
 */
public enum ItemKind {
    SKIN("skin"), EYES("eyes"), HAIR("hair"), HAT("hat"), TOP("top"), BOTTOM("bottom"), SHOES("shoes"),
    FULL("clothes"), ACCESSORY("accessory");

    public final String folder;

    ItemKind(String folder) {
        this.folder = folder;
    }

    /** The kind of item a slot holds; the three accessory slots share one. */
    public static ItemKind of(OutfitSlot slot) {
        return byFolder(slot.folder).orElseThrow();
    }

    public static Optional<ItemKind> byFolder(String folder) {
        for (ItemKind kind : values()) {
            if (kind.folder.equals(folder)) {
                return Optional.of(kind);
            }
        }
        return Optional.empty();
    }
}
