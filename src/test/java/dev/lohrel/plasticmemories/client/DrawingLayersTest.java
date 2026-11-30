package dev.lohrel.plasticmemories.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lohrel.plasticmemories.npc.AppearanceParts;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.Occasion;
import dev.lohrel.plasticmemories.npc.Outfit;
import dev.lohrel.plasticmemories.npc.OutfitSlot;
import java.util.List;
import org.junit.jupiter.api.Test;

final class DrawingLayersTest {
    private static final String TOP = "c:" + "1".repeat(32);
    private static final String BOTTOM = "c:" + "2".repeat(32);

    private static final NpcAppearance DRESSED = NpcAppearance.DEFAULT.withSkin("tan").withEyes("blue")
            .withOutfit(Occasion.EVERYDAY, Outfit.EMPTY.with(OutfitSlot.HAIR, "long_black")
                    .with(OutfitSlot.TOP, TOP).with(OutfitSlot.BOTTOM, BOTTOM));

    /** The bath outfit the wardrobe starts: everyday hair and the towel. */
    private static final NpcAppearance BATH = DRESSED.withOutfit(Occasion.BATHWEAR,
            Outfit.EMPTY.with(OutfitSlot.HAIR, Outfit.AS_EVERYDAY).with(OutfitSlot.FULL, AppearanceParts.TOWEL));

    @Test
    void redrawingTheTowelIsNotCoveredByTheTowel() {
        assertEquals(List.of("skin/tan", "eyes/blue", "clothes/drawing", "hair/long_black"),
                DrawingLayers.of(BATH, Occasion.BATHWEAR, OutfitSlot.FULL, "clothes", true));
    }

    @Test
    void aNewBathPieceWithNoBathOutfitIsNotCoveredByTheTowel() {
        assertEquals(List.of("skin/tan", "eyes/blue", "clothes/drawing"),
                DrawingLayers.of(DRESSED, Occasion.BATHWEAR, OutfitSlot.FULL, "clothes", true));
    }

    @Test
    void theDrawingTakesThePlaceOfThePartItReplaces() {
        assertEquals(List.of("skin/tan", "eyes/blue", "bottom/" + BOTTOM, "top/drawing", "hair/long_black"),
                DrawingLayers.of(DRESSED, Occasion.EVERYDAY, OutfitSlot.TOP, "top", true));
        assertEquals(List.of("skin/tan", "eyes/blue", "bottom/" + BOTTOM, "hair/long_black"),
                DrawingLayers.of(DRESSED, Occasion.EVERYDAY, OutfitSlot.TOP, "top", false));
    }

    @Test
    void aFullOutfitBeingDrawnHidesTopAndBottom() {
        assertEquals(List.of("skin/tan", "eyes/blue", "clothes/drawing", "hair/long_black"),
                DrawingLayers.of(DRESSED, Occasion.EVERYDAY, OutfitSlot.FULL, "clothes", true));
    }

    @Test
    void aTopUnderAFullOutfitStaysUnderIt() {
        NpcAppearance robed = DRESSED.withOutfit(Occasion.EVERYDAY,
                DRESSED.outfits().get(Occasion.EVERYDAY).with(OutfitSlot.FULL, "robe"));
        assertEquals(List.of("skin/tan", "eyes/blue", "top/drawing", "clothes/robe", "hair/long_black"),
                DrawingLayers.of(robed, Occasion.EVERYDAY, OutfitSlot.TOP, "top", true));
    }

    @Test
    void theBodyIsDrawnInItsOwnPlace() {
        assertEquals("skin/drawing", DrawingLayers.of(DRESSED, Occasion.EVERYDAY, null, "skin", true).get(0));
        assertEquals(List.of("skin/tan", "eyes/drawing", "bottom/" + BOTTOM, "top/" + TOP, "hair/long_black"),
                DrawingLayers.of(DRESSED, Occasion.EVERYDAY, null, "eyes", true));
    }
}
