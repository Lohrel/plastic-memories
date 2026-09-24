package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class FaceAreaTest {
    private static final int EYE = 0xFF3C6EC8;
    private static final int LASH = FaceArea.LASH;

    private static final class Grid implements Picture {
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

    /** The built-in eyes: two pixels each, on the fifth row of the face. */
    private static Grid eyes() {
        Grid grid = new Grid();
        for (int x : new int[] {9, 10, 13, 14}) {
            grid.set(x, 12, EYE);
        }
        return grid;
    }

    private static int count(Grid grid, int colour) {
        int n = 0;
        for (int y = 8; y < 16; y++) {
            for (int x = 8; x < 16; x++) {
                n += grid.get(x, y) == colour ? 1 : 0;
            }
        }
        return n;
    }

    @Test
    void closedEyesAreALashLineWhereTheEyesWere() {
        Grid grid = eyes();
        FaceArea.apply(grid, NpcExpression.CLOSED, true);

        for (int x : new int[] {9, 10, 13, 14}) {
            assertEquals(LASH, grid.get(x, 12));
        }
        assertEquals(4, count(grid, LASH));
        assertEquals(0, count(grid, EYE));
    }

    @Test
    void happyEyesAreTheLineRaisedAPixel() {
        Grid grid = eyes();
        FaceArea.apply(grid, NpcExpression.HAPPY, true);

        assertEquals(LASH, grid.get(9, 11));
        assertEquals(0, grid.get(9, 12));
        assertEquals(4, count(grid, LASH));
    }

    /** Sad: the inner end of each brow up; angry: the inner end down. The eyes stay open. */
    @Test
    void sadAndAngryAddBrows() {
        Grid sad = eyes();
        FaceArea.apply(sad, NpcExpression.SAD, true);
        assertEquals(LASH, sad.get(10, 10));
        assertEquals(LASH, sad.get(9, 11));
        assertEquals(LASH, sad.get(13, 10));
        assertEquals(LASH, sad.get(14, 11));
        assertEquals(4, count(sad, EYE));

        Grid angry = eyes();
        FaceArea.apply(angry, NpcExpression.ANGRY, true);
        assertEquals(LASH, angry.get(10, 11));
        assertEquals(LASH, angry.get(9, 10));
    }

    @Test
    void aDrawnExpressionIsUsedAsDrawn() {
        Grid grid = eyes();
        grid.set(3, 5, 0xFFFF0000);   // closed block (0, 0): face row 5, column 3

        FaceArea.apply(grid, NpcExpression.CLOSED, true);

        assertEquals(0xFFFF0000, grid.get(11, 13));
        assertEquals(0, grid.get(9, 12));
    }

    /** Only the eyes layer has faces made for it; another layer keeps its face unless it draws one. */
    @Test
    void otherLayersKeepTheirFaceUnlessTheyDrawOne() {
        Grid skin = eyes();
        FaceArea.apply(skin, NpcExpression.CLOSED, false);

        assertEquals(EYE, skin.get(9, 12));
    }

    @Test
    void neutralChangesNothing() {
        Grid grid = eyes();
        FaceArea.apply(grid, NpcExpression.NEUTRAL, true);

        assertEquals(4, count(grid, EYE));
    }

    @Test
    void eachExpressionHasItsBlockInTheUnusedTopRow() {
        assertEquals(NpcExpression.CLOSED, FaceArea.blockAt(0, 0));
        assertEquals(NpcExpression.HAPPY, FaceArea.blockAt(31, 7));
        assertEquals(NpcExpression.SAD, FaceArea.blockAt(32, 0));
        assertEquals(NpcExpression.ANGRY, FaceArea.blockAt(63, 7));
        assertEquals(null, FaceArea.blockAt(8, 0));
        assertEquals(null, FaceArea.blockAt(0, 8));
    }

    /** Eyes at the very top of the face have no room for a brow: none is drawn over them. */
    @Test
    void eyesAtTheTopGetNoBrowOverThem() {
        Grid grid = new Grid();
        grid.set(9, 8, EYE);
        grid.set(10, 8, EYE);

        FaceArea.apply(grid, NpcExpression.ANGRY, true);

        assertEquals(EYE, grid.get(9, 8));
        assertEquals(EYE, grid.get(10, 8));
        assertEquals(0, count(grid, LASH));
    }

    @Test
    void aOneColumnEyeGetsAOnePixelBrow() {
        Grid grid = new Grid();
        grid.set(10, 12, EYE);

        FaceArea.apply(grid, NpcExpression.SAD, true);

        assertEquals(1, count(grid, LASH));
        assertEquals(LASH, grid.get(10, 10));
    }
}
