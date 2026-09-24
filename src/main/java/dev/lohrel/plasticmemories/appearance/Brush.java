package dev.lohrel.plasticmemories.appearance;

import java.util.ArrayList;
import java.util.List;

/**
 * The part editor's brush (ADR 018): how big, what shape, and what it does to the pixels it covers.
 *
 * @param size 1 to MAX_SIZE pixels across
 */
public record Brush(int size, Shape shape, Mode mode) {
    public static final int MAX_SIZE = 4;

    public enum Shape { SQUARE, ROUND }

    /**
     * NORMAL paints the colour; LIGHTEN and DARKEN shade what is there (once per stroke, never clear
     * pixels); DITHER paints the colour on every other pixel, in a checkerboard.
     */
    public enum Mode { NORMAL, LIGHTEN, DARKEN, DITHER }

    public Brush {
        size = Math.clamp(size, 1, MAX_SIZE);
    }

    /**
     * The pixels the brush covers at (x, y): centred on it, an even size leaning right and down. A
     * round brush leaves out the corners (a plus at 3, a rounded square at 4); at 1 and 2 there are no
     * corners to leave out, so round and square are the same.
     */
    public List<int[]> footprint(int x, int y) {
        List<int[]> points = new ArrayList<>();
        int low = -(size - 1) / 2;
        int high = size / 2;
        double centre = (low + high) / 2.0;
        double reach = size / 2.0 * (size / 2.0) - (size % 2 == 1 ? 0.25 : 0.0);
        for (int dy = low; dy <= high; dy++) {
            for (int dx = low; dx <= high; dx++) {
                double distance = (dx - centre) * (dx - centre) + (dy - centre) * (dy - centre);
                if (size == 1 || shape == Shape.SQUARE || distance < reach) {
                    points.add(new int[] {x + dx, y + dy});
                }
            }
        }
        return points;
    }
}
