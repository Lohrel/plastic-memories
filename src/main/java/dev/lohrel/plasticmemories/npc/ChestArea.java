package dev.lohrel.plasticmemories.npc;

/**
 * The chest's own texture area (ADR 017): the torso's chest rows at twice the resolution, so a bigger
 * chest stays sharp. It lives in the strip the player-skin layout leaves unused (x 56-63, y 16-47),
 * as four 8x8 blocks: the right and left halves of the chest, then the same for the jacket layer.
 *
 * <p>A block a part leaves empty is filled from its own torso, each pixel doubled, so it follows the
 * clothes; a player may draw a block by hand instead, to fit the clothes over the chest.
 */
public final class ChestArea {
    public static final int LEFT = 56;
    public static final int TOP = 16;
    /** The torso's chest rows, from the top of its front face: 1.5 to 5.5, where the wedges sit. */
    public static final float FIRST_ROW = 1.5f;
    public static final float ROWS = 4.0f;

    /** Reads and writes a 64x64 picture's pixels, whatever the colour order: only alpha (top byte) matters here. */
    public interface Pixels {
        int get(int x, int y);

        void set(int x, int y, int value);
    }

    public static final int BLOCKS = 4;
    /** Per block: {torso front x, torso front y, block y, half (0 right, 1 left)}. */
    private static final int[][] BLOCK = {
            {20, 20, TOP, 0}, {20, 20, TOP + 8, 1}, {20, 36, TOP + 16, 0}, {20, 36, TOP + 24, 1}};

    private ChestArea() {
    }

    /** Which block (0-3) a pixel is in, or -1 outside the chest area. */
    public static int blockAt(int x, int y) {
        if (x < LEFT || x >= LEFT + 8 || y < TOP || y >= TOP + 8 * BLOCKS) {
            return -1;
        }
        return (y - TOP) / 8;
    }

    /** Fills each block from its torso, unless something is drawn in it already. */
    public static void fitIfEmpty(Pixels picture) {
        for (int block = 0; block < BLOCKS; block++) {
            if (empty(picture, block)) {
                fit(picture, block);
            }
        }
    }

    /** Fills every block from the torso, replacing what was there. */
    public static void fit(Pixels picture) {
        for (int block = 0; block < BLOCKS; block++) {
            fit(picture, block);
        }
    }

    public static boolean empty(Pixels picture, int block) {
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                if ((picture.get(LEFT + x, BLOCK[block][2] + y) >>> 24) != 0) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Chest column c (0-15 across both halves) is torso column c / 2; chest row k (0-7) starts at the
     * half-pixel edge, so it is torso row 1 + (k + 1) / 2: rows 1, 2, 2, 3, 3, 4, 4, 5.
     */
    public static void fit(Pixels picture, int block) {
        int[] b = BLOCK[block];
        for (int k = 0; k < 8; k++) {
            for (int c = 0; c < 8; c++) {
                picture.set(LEFT + c, b[2] + k, picture.get(b[0] + (b[3] * 8 + c) / 2, b[1] + 1 + (k + 1) / 2));
            }
        }
    }

    /** Clears a block, as a part saves one that should keep following its torso. */
    public static void clear(Pixels picture, int block) {
        for (int k = 0; k < 8; k++) {
            for (int c = 0; c < 8; c++) {
                picture.set(LEFT + c, BLOCK[block][2] + k, 0);
            }
        }
    }
}
