package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class PaperDollTest {
    private static final class Grid implements Picture {
        final int[] pixels = new int[64 * 64];

        @Override
        public int get(int x, int y) {
            return pixels[y * 64 + x];
        }

        @Override
        public void set(int x, int y, int argb) {
            pixels[y * 64 + x] = argb;
        }

        Grid fill(int x, int y, int w, int h, int argb) {
            for (int dy = 0; dy < h; dy++) {
                for (int dx = 0; dx < w; dx++) {
                    set(x + dx, y + dy, argb);
                }
            }
            return this;
        }
    }

    private static int at(int[] doll, int x, int y) {
        return doll[y * PaperDoll.WIDTH + x];
    }

    /** Seen from the front: her right arm on the left of the picture, as a person facing you. */
    @Test
    void theFrontOfEveryBoxLandsWhereItIsSeen() {
        Grid skin = new Grid()
                .fill(8, 8, 8, 8, 0xFF110000)      // head front
                .fill(20, 20, 8, 12, 0xFF220000)   // torso front
                .fill(44, 20, 4, 12, 0xFF330000)   // right arm front
                .fill(36, 52, 4, 12, 0xFF440000)   // left arm front
                .fill(4, 20, 4, 12, 0xFF550000)    // right leg front
                .fill(20, 52, 4, 12, 0xFF660000);  // left leg front

        int[] doll = PaperDoll.front(skin);

        assertEquals(16 * 32, doll.length);
        assertEquals(0xFF110000, at(doll, 4, 0));
        assertEquals(0xFF110000, at(doll, 11, 7));
        assertEquals(0xFF220000, at(doll, 4, 8));
        assertEquals(0xFF330000, at(doll, 0, 8));
        assertEquals(0xFF440000, at(doll, 12, 19));
        assertEquals(0xFF550000, at(doll, 4, 20));
        assertEquals(0xFF660000, at(doll, 8, 31));
        assertEquals(0, at(doll, 0, 0), "nothing beside the head");
    }

    /** The outer layers (hat, jacket, sleeves, trousers) go over the boxes, see-through where they are. */
    @Test
    void outerLayersGoOver() {
        Grid skin = new Grid()
                .fill(8, 8, 8, 8, 0xFF110000)
                .fill(40, 8, 8, 2, 0xFF00FF00)     // hat front, top two rows
                .fill(20, 20, 8, 12, 0xFF220000)
                .fill(20, 36, 8, 12, 0x800000FF);  // jacket front, half see-through

        int[] doll = PaperDoll.front(skin);

        assertEquals(0xFF00FF00, at(doll, 4, 0));
        assertEquals(0xFF110000, at(doll, 4, 2));
        int blended = at(doll, 4, 8);
        assertEquals(0xFF, blended >>> 24);
        assertEquals(0x80, blended & 0xFF, "half the jacket's blue over the torso");
    }

    /** Slim arms are three pixels wide: the fourth column of the layout is the arm's side, not its front. */
    @Test
    void slimArmsShowThreeColumnsOfFront() {
        Grid skin = new Grid()
                .fill(44, 20, 3, 12, 0xFF330000)   // right arm front, slim
                .fill(47, 20, 1, 12, 0xFF990000)   // its inner side
                .fill(36, 52, 3, 12, 0xFF440000);  // left arm front, slim

        int[] doll = PaperDoll.front(skin, true);

        assertEquals(0xFF330000, at(doll, 1, 8));
        assertEquals(0xFF330000, at(doll, 3, 8));
        assertEquals(0, at(doll, 0, 8), "nothing where a wide arm's fourth column would be");
        assertEquals(0xFF440000, at(doll, 12, 8));
        assertEquals(0, at(doll, 15, 8));
    }
}
