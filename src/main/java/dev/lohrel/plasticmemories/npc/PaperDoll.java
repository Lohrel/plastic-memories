package dev.lohrel.plasticmemories.npc;

/**
 * The front of a dressed NPC as a small flat picture (16x32), cut from her 64x64 skin: what a wardrobe
 * thumbnail shows (ADR 032 §8). Seen as a person facing you, her right arm is on the left.
 */
public final class PaperDoll {
    public static final int WIDTH = 16;
    public static final int HEIGHT = 32;

    /** {from x, from y, width, height, to x, to y}: each box's front, then its outer layer's, over it. */
    private static final int[][] FRONTS = {
            {8, 8, 8, 8, 4, 0}, {20, 20, 8, 12, 4, 8}, {44, 20, 4, 12, 0, 8}, {36, 52, 4, 12, 12, 8},
            {4, 20, 4, 12, 4, 20}, {20, 52, 4, 12, 8, 20},
            {40, 8, 8, 8, 4, 0}, {20, 36, 8, 12, 4, 8}, {44, 36, 4, 12, 0, 8}, {52, 52, 4, 12, 12, 8},
            {4, 36, 4, 12, 4, 20}, {4, 52, 4, 12, 8, 20}};

    private PaperDoll() {
    }

    /** The same for slim arms (ADR 017): three pixels of front each, drawn against the body. */
    private static final int[][] SLIM_FRONTS = {
            {8, 8, 8, 8, 4, 0}, {20, 20, 8, 12, 4, 8}, {44, 20, 3, 12, 1, 8}, {36, 52, 3, 12, 12, 8},
            {4, 20, 4, 12, 4, 20}, {20, 52, 4, 12, 8, 20},
            {40, 8, 8, 8, 4, 0}, {20, 36, 8, 12, 4, 8}, {44, 36, 3, 12, 1, 8}, {52, 52, 3, 12, 12, 8},
            {4, 36, 4, 12, 4, 20}, {4, 52, 4, 12, 8, 20}};

    /** ARGB pixels, row by row; clear where nothing is. */
    public static int[] front(Picture skin) {
        return front(skin, false);
    }

    /** As {@link #front(Picture)}, for a skin in the slim layout when {@code slim}. */
    public static int[] front(Picture skin, boolean slim) {
        int[] doll = new int[WIDTH * HEIGHT];
        for (int[] box : slim ? SLIM_FRONTS : FRONTS) {
            for (int dy = 0; dy < box[3]; dy++) {
                for (int dx = 0; dx < box[2]; dx++) {
                    int at = (box[5] + dy) * WIDTH + box[4] + dx;
                    doll[at] = over(doll[at], skin.get(box[0] + dx, box[1] + dy));
                }
            }
        }
        return doll;
    }

    private static int over(int below, int above) {
        int alpha = above >>> 24;
        if (alpha == 255 || (below >>> 24) == 0) {
            return alpha == 0 ? below : above;
        }
        if (alpha == 0) {
            return below;
        }
        int result = 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int b = (below >>> shift) & 0xFF;
            int a = (above >>> shift) & 0xFF;
            result |= ((a * alpha + b * (255 - alpha)) / 255) << shift;
        }
        return result;
    }
}
