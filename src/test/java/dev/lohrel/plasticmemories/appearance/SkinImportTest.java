package dev.lohrel.plasticmemories.appearance;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.npc.SkinLayout;
import org.junit.jupiter.api.Test;

final class SkinImportTest {
    private static final int TONE = 0xFFE0B090;
    private static final int SHADED_TONE = 0xFFD0A080;
    private static final int EYE = 0xFF3050C0;
    private static final int HAIR = 0xFF5A3A20;
    private static final int SHIRT = 0xFFC03030;
    private static final int MOUTH = 0xFF803030;

    private static void set(int[] skin, int x, int y, int argb) {
        skin[y * 64 + x] = argb;
    }

    private static int at(int[] skin, int x, int y) {
        return skin[y * 64 + x];
    }

    /** A plain skin: skin-toned everywhere on the inner boxes, with a face, hair and a shirt. */
    private static int[] sample() {
        int[] skin = new int[64 * 64];
        for (SkinLayout.Face face : SkinLayout.FACES) {
            if (SkinImport.inner(face.box())) {
                for (int y = face.y(); y < face.y() + face.height(); y++) {
                    for (int x = face.x(); x < face.x() + face.width(); x++) {
                        set(skin, x, y, TONE);
                    }
                }
            }
        }
        set(skin, 12, 13, SHADED_TONE);
        set(skin, 9, 12, EYE);
        set(skin, 10, 12, EYE);
        set(skin, 9, 8, HAIR);
        set(skin, 11, 14, MOUTH);
        set(skin, 10, 2, HAIR);
        set(skin, 20, 24, SHIRT);
        set(skin, 40, 10, HAIR);   // hat layer
        set(skin, 21, 40, SHIRT);  // jacket layer
        set(skin, 0, 0, 0xFF00FF00); // outside every face in a normal skin
        return skin;
    }

    @Test
    void theSkinToneIsTheFacesMostCommonColour() {
        assertEquals(TONE, SkinImport.skinTone(sample()));
    }

    @Test
    void theFirstSplitGuessesByPlaceAndColour() {
        SkinImport.Layer[] owners = SkinImport.firstSplit(sample(), TONE);

        assertEquals(SkinImport.Layer.EYES, owners[12 * 64 + 9]);
        assertEquals(SkinImport.Layer.HAIR, owners[8 * 64 + 9]);
        assertEquals(SkinImport.Layer.SKIN, owners[14 * 64 + 11]);
        assertEquals(SkinImport.Layer.SKIN, owners[13 * 64 + 12]);
        assertEquals(SkinImport.Layer.HAIR, owners[2 * 64 + 10]);
        assertEquals(SkinImport.Layer.TOP, owners[24 * 64 + 20]);
        assertEquals(SkinImport.Layer.HAIR, owners[10 * 64 + 40]);
        assertEquals(SkinImport.Layer.TOP, owners[40 * 64 + 21]);
        assertEquals(null, owners[0]);
    }

    /** Where something else covered the body, the skin layer is filled with the skin tone. */
    @Test
    void theSkinLayerHasNoHoles() {
        LayerSorting sorting = new LayerSorting(sample());

        assertEquals(TONE, at(sorting.layer(SkinImport.Layer.SKIN), 20, 24));
        assertEquals(TONE, at(sorting.layer(SkinImport.Layer.SKIN), 9, 12));
        assertEquals(SHIRT, at(sorting.layer(SkinImport.Layer.TOP), 20, 24));
        assertEquals(0, at(sorting.layer(SkinImport.Layer.TOP), 9, 12));
        assertEquals(EYE, at(sorting.layer(SkinImport.Layer.EYES), 9, 12));
        // Outer layers are not filled: they are see-through by design.
        assertEquals(0, at(sorting.layer(SkinImport.Layer.SKIN), 41, 10));
        // Pixels outside the model are dropped from every layer.
        for (SkinImport.Layer layer : SkinImport.Layer.values()) {
            assertEquals(0, at(sorting.layer(layer), 0, 0));
        }
    }

    /** Old 64x32 skins get their left arm and leg the way the game makes them: the right ones, mirrored. */
    @Test
    void anOldSkinIsWidenedLikeTheGameDoes() {
        int[] old = new int[64 * 32];
        old[20 * 64 + 4] = SHIRT;   // right leg, front, first column
        old[20 * 64 + 44] = HAIR;   // right arm, front, first column

        int[] upgraded = SkinImport.upgradeLegacy(old);

        assertEquals(SHIRT, at(upgraded, 4, 20));
        assertEquals(SHIRT, at(upgraded, 23, 52));
        assertEquals(HAIR, at(upgraded, 39, 52));
    }

    @Test
    void slimArmsAreFoundByTheStripTheyLeaveEmpty() {
        int[] wide = sample();
        assertFalse(SkinImport.slim(wide));

        int[] slim = sample();
        for (int y = 20; y < 32; y++) {
            set(slim, 54, y, 0);
            set(slim, 55, y, 0);
        }
        assertTrue(SkinImport.slim(slim));
    }

    /** A slim skin widened for our parts comes back exactly when the game narrows it again. */
    @Test
    void wideningASlimSkinIsUndoneByNarrowing() {
        int[] slim = new int[64 * 64];
        for (int i = 0; i < slim.length; i++) {
            slim[i] = 0xFF000000 | i;
        }
        int[] widened = slim.clone();
        SkinLayout.widenArms(SkinImport.picture(widened));
        int[] back = widened.clone();
        SkinLayout.narrowArms(SkinImport.picture(back));

        for (int[] area : SkinLayout.armAreas()) {
            for (int[] move : SkinLayout.slimMoves()) {
                for (int y = move[3]; y < move[3] + move[4]; y++) {
                    for (int x = 0; x < move[2]; x++) {
                        int px = area[0] + move[1] + x;
                        int py = area[1] + y;
                        assertEquals(at(slim, px, py), at(back, px, py), px + "," + py);
                    }
                }
            }
        }
    }

    /** A blank name would save parts called just "skin" or "clothes", over the player's own. */
    @Test
    void anImportNeedsARealName() {
        assertFalse(SkinImport.validName(""));
        assertFalse(SkinImport.validName("   "));
        assertFalse(SkinImport.validName("x".repeat(30)));
        assertFalse(SkinImport.validName("Mia/../x"));
        assertTrue(SkinImport.validName("Mia"));
    }

    /** An empty skin, or one with nothing in the arm, is not taken for slim; old skins are always wide. */
    @Test
    void slimIsNotGuessedFromNothing() {
        assertFalse(SkinImport.slim(new int[64 * 64]));
        int[] slim = sample();
        for (int y = 20; y < 32; y++) {
            set(slim, 54, y, 0);
            set(slim, 55, y, 0);
        }
        assertTrue(SkinImport.slim(slim));
    }

    @Test
    void wideningFillsTheColumnsSlimArmsDoNotHave() {
        int[] skin = new int[64 * 64];
        set(skin, 46, 20, SHIRT);   // slim right arm front, last column
        SkinLayout.widenArms(SkinImport.picture(skin));

        assertEquals(SHIRT, at(skin, 46, 20));
        assertEquals(SHIRT, at(skin, 47, 20));
    }

    /**
     * Like the game: an old skin whose hat area has no clear pixel at all had a solid background
     * there, which is cleared; half-clear pixels on the body are made solid.
     */
    @Test
    void oldSkinsGetTheGamesFixes() {
        int[] old = new int[64 * 32];
        for (int y = 0; y < 32; y++) {
            for (int x = 32; x < 64; x++) {
                old[y * 64 + x] = 0xFF000000;
            }
        }
        old[10 * 64 + 10] = 0x80E0B090;

        int[] upgraded = SkinImport.upgradeLegacy(old);
        SkinImport.solidBody(upgraded);

        assertEquals(0, at(upgraded, 40, 10));
        assertEquals(0xFFE0B090, at(upgraded, 10, 10));
    }

    /** A downloaded skin's clothes split by place (ADR 032 §10): torso and arms a top, legs a bottom, feet shoes. */
    @Test
    void clothesSplitIntoTopBottomAndShoes() {
        int[] skin = sample();
        int jeans = 0xFF3040A0;
        int boots = 0xFF402010;
        set(skin, 5, 20, jeans);       // right leg front, top row
        set(skin, 5, 31, boots);       // right leg front, lowest row
        set(skin, 9, 17, boots);       // right leg sole
        set(skin, 5, 33, 0);           // (keep the trouser layer's top clear)
        set(skin, 5, 63, boots);       // left trouser layer, lowest row
        set(skin, 45, 24, SHIRT);      // right arm front

        SkinImport.Layer[] owners = SkinImport.firstSplit(skin, TONE);

        assertEquals(SkinImport.Layer.BOTTOM, owners[20 * 64 + 5]);
        assertEquals(SkinImport.Layer.SHOES, owners[31 * 64 + 5]);
        assertEquals(SkinImport.Layer.SHOES, owners[17 * 64 + 9]);
        assertEquals(SkinImport.Layer.SHOES, owners[63 * 64 + 5]);
        assertEquals(SkinImport.Layer.TOP, owners[24 * 64 + 45]);
    }

    /** The built-in skins' underclothes: their dark pixels on the body below the head, nothing else. */
    @Test
    void underclothesAreTheBuiltInSkinsDarkPixelsBelowTheHead() {
        int[] builtIn = sample();
        set(builtIn, 22, 23, 0xFF484048);   // torso front: underclothes
        set(builtIn, 5, 21, 0xFF404850);    // leg: underclothes
        set(builtIn, 9, 9, 0xFF202020);     // head: not underclothes (eyes, brows)

        int[] template = SkinImport.underclothes(builtIn);

        assertEquals(0xFF484048, at(template, 22, 23));
        assertEquals(0xFF404850, at(template, 5, 21));
        assertEquals(0, at(template, 9, 9));
        assertEquals(0, at(template, 22, 24), "skin is not underclothes");
    }

    /**
     * The body under a dressed skin (ADR 032 §10): the tone where the clothes were, and the built-in
     * underclothes over it, so taking every item off never shows more than a swimsuit (ADR 017).
     */
    @Test
    void theBodyLayerWearsTheUnderclothes() {
        int[] builtIn = sample();
        set(builtIn, 20, 24, TONE);         // a built-in skin wears no shirt
        set(builtIn, 22, 23, 0xFF484048);
        LayerSorting sorting = new LayerSorting(sample());
        sorting.setUnderclothes(SkinImport.underclothes(builtIn));

        int[] body = sorting.layer(SkinImport.Layer.SKIN);

        assertEquals(0xFF484048, at(body, 22, 23));
        assertEquals(TONE, at(body, 20, 24), "the shirt's place filled with the tone");
    }
}
