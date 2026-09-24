package dev.lohrel.plasticmemories.appearance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class LayerSortingTest {
    private static final int TONE = 0xFFE0B090;
    private static final int SHIRT = 0xFFC03030;
    private static final int OTHER = 0xFF30C030;

    /** A torso front of shirt, with a skin-toned face so the tone is found. */
    private static int[] skin() {
        int[] skin = new int[64 * 64];
        for (int y = 8; y < 16; y++) {
            for (int x = 8; x < 16; x++) {
                skin[y * 64 + x] = TONE;
            }
        }
        for (int y = 20; y < 32; y++) {
            for (int x = 20; x < 28; x++) {
                skin[y * 64 + x] = SHIRT;
            }
        }
        skin[25 * 64 + 22] = OTHER;
        return skin;
    }

    @Test
    void theBrushMovesAPixelToTheChosenLayer() {
        LayerSorting sorting = new LayerSorting(skin());
        sorting.beginStroke();
        sorting.assign(20, 20, SkinImport.Layer.HAIR);

        assertEquals(SkinImport.Layer.HAIR, sorting.owner(20, 20));
        assertEquals(SHIRT, sorting.layer(SkinImport.Layer.HAIR)[20 * 64 + 20]);
        assertEquals(0, sorting.layer(SkinImport.Layer.CLOTHES)[20 * 64 + 20]);
    }

    /** One click takes a whole patch of one colour, within its face; other colours stay. */
    @Test
    void theWandTakesAPatchOfOneColour() {
        LayerSorting sorting = new LayerSorting(skin());
        sorting.wand(20, 20, SkinImport.Layer.SKIN);

        assertEquals(SkinImport.Layer.SKIN, sorting.owner(27, 31));
        assertEquals(SkinImport.Layer.CLOTHES, sorting.owner(22, 25));
        assertEquals(SkinImport.Layer.SKIN, sorting.owner(12, 12));
    }

    @Test
    void aSelectionMovesAllAtOnce() {
        LayerSorting sorting = new LayerSorting(skin());
        sorting.assignRect(20, 20, 21, 21, SkinImport.Layer.EYES);

        assertEquals(SkinImport.Layer.EYES, sorting.owner(21, 21));
        assertEquals(SkinImport.Layer.CLOTHES, sorting.owner(22, 22));
    }

    @Test
    void aNewSkinToneRefillsTheHoles() {
        LayerSorting sorting = new LayerSorting(skin());
        sorting.setTone(0xFF805030);

        assertEquals(0xFF805030, sorting.layer(SkinImport.Layer.SKIN)[24 * 64 + 20]);
        assertEquals(0xFF805030, sorting.tone());
    }

    @Test
    void sortingCanBeUndoneAndRedone() {
        LayerSorting sorting = new LayerSorting(skin());
        sorting.wand(20, 20, SkinImport.Layer.SKIN);

        assertTrue(sorting.undo());
        assertEquals(SkinImport.Layer.CLOTHES, sorting.owner(20, 20));
        assertTrue(sorting.redo());
        assertEquals(SkinImport.Layer.SKIN, sorting.owner(20, 20));
    }

    /** Pixels the skin leaves clear stay clear: there is nothing there to sort. */
    @Test
    void clearPixelsHaveNoOwner() {
        LayerSorting sorting = new LayerSorting(skin());
        sorting.beginStroke();
        sorting.assign(40, 20, SkinImport.Layer.HAIR);

        assertEquals(null, sorting.owner(40, 20));
    }
}
