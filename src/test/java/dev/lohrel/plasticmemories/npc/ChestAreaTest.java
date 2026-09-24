package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class ChestAreaTest {
    /** A plain 64x64 picture for the tests. */
    private static final class Picture implements ChestArea.Pixels {
        final int[] pixels = new int[64 * 64];

        @Override
        public int get(int x, int y) {
            return pixels[y * 64 + x];
        }

        @Override
        public void set(int x, int y, int value) {
            pixels[y * 64 + x] = value;
        }
    }

    /**
     * The chest's own area is the torso's chest rows at twice the size: each torso pixel becomes two
     * across and (from the half-pixel edge on) two down, so a bigger chest stays sharp.
     */
    @Test
    void anEmptyChestIsFilledFromTheTorsoAtDoubleSize() {
        Picture picture = new Picture();
        picture.set(20, 21, 0xFF000001);   // torso front, column 0, row 1
        picture.set(20, 22, 0xFF000002);   // row 2
        picture.set(24, 25, 0xFF000005);   // column 4, row 5
        picture.set(20, 37, 0xFF0000AA);   // jacket front, column 0, row 1

        ChestArea.fitIfEmpty(picture);

        assertEquals(0xFF000001, picture.get(56, 16));
        assertEquals(0xFF000001, picture.get(57, 16));
        assertEquals(0xFF000002, picture.get(56, 17));
        assertEquals(0xFF000002, picture.get(56, 18));
        // The second half of the torso goes to the second block.
        assertEquals(0xFF000005, picture.get(56, 24 + 7));
        assertEquals(0xFF0000AA, picture.get(57, 32));
    }

    /** A chest someone drew is theirs: it is never overwritten by the torso. */
    @Test
    void aDrawnChestIsLeftAlone() {
        Picture picture = new Picture();
        picture.set(20, 21, 0xFF000001);
        picture.set(60, 20, 0xFF123456);

        ChestArea.fitIfEmpty(picture);

        assertEquals(0, picture.get(56, 16));
        assertEquals(0xFF123456, picture.get(60, 20));
    }

    @Test
    void refittingReplacesADrawnChest() {
        Picture picture = new Picture();
        picture.set(20, 21, 0xFF000001);
        picture.set(56, 16, 0xFF123456);

        ChestArea.fit(picture);

        assertEquals(0xFF000001, picture.get(56, 16));
    }

    /** The chest area sits where the player-skin layout has nothing: no face of the model uses it. */
    @Test
    void theChestAreaIsFreeInTheSkinLayout() {
        for (int y = ChestArea.TOP; y < ChestArea.TOP + 32; y++) {
            for (int x = ChestArea.LEFT; x < ChestArea.LEFT + 8; x++) {
                String label = SkinLayout.faceAt(x, y).orElseThrow().label();
                assertTrue(label.startsWith("Chest"), label);
            }
        }
    }

    /** Each half is its own: drawing one half by hand still fills the other from the torso. */
    @Test
    void aHalfDrawnChestFillsTheOtherHalf() {
        Picture picture = new Picture();
        picture.set(24, 21, 0xFF000007);
        picture.set(56, 16, 0xFF123456);

        ChestArea.fitIfEmpty(picture);

        assertEquals(0xFF123456, picture.get(56, 16));
        assertEquals(0xFF000007, picture.get(56, 24));
    }

    @Test
    void everyChestPixelBelongsToOneBlock() {
        assertEquals(0, ChestArea.blockAt(56, 16));
        assertEquals(1, ChestArea.blockAt(63, 31));
        assertEquals(3, ChestArea.blockAt(60, 47));
        assertEquals(-1, ChestArea.blockAt(55, 20));
        assertEquals(-1, ChestArea.blockAt(60, 48));
    }
}
