package dev.lohrel.plasticmemories.appearance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

final class BrushTest {
    private static boolean covers(List<int[]> points, int x, int y) {
        return points.stream().anyMatch(p -> p[0] == x && p[1] == y);
    }

    @Test
    void sizeOneIsOnePixel() {
        assertEquals(1, new Brush(1, Brush.Shape.ROUND, Brush.Mode.NORMAL).footprint(10, 10).size());
    }

    @Test
    void aSquareBrushCoversItsWholeSquare() {
        List<int[]> three = new Brush(3, Brush.Shape.SQUARE, Brush.Mode.NORMAL).footprint(10, 10);

        assertEquals(9, three.size());
        assertTrue(covers(three, 9, 9));
        assertTrue(covers(three, 11, 11));
    }

    /** A round brush of three is a plus; of four, a square with its corners off. */
    @Test
    void aRoundBrushLeavesTheCornersOut() {
        List<int[]> three = new Brush(3, Brush.Shape.ROUND, Brush.Mode.NORMAL).footprint(10, 10);
        List<int[]> four = new Brush(4, Brush.Shape.ROUND, Brush.Mode.NORMAL).footprint(10, 10);

        assertEquals(5, three.size());
        assertFalse(covers(three, 9, 9));
        assertEquals(12, four.size());
        assertFalse(covers(four, 9, 9));
        assertTrue(covers(four, 9, 10));
    }

    @Test
    void theSizeIsKeptInRange() {
        assertEquals(Brush.MAX_SIZE, new Brush(99, Brush.Shape.SQUARE, Brush.Mode.NORMAL).size());
        assertEquals(1, new Brush(0, Brush.Shape.SQUARE, Brush.Mode.NORMAL).size());
    }
}
