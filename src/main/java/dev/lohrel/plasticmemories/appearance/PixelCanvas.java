package dev.lohrel.plasticmemories.appearance;

import dev.lohrel.plasticmemories.npc.PartPixels;
import dev.lohrel.plasticmemories.npc.SkinLayout;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The picture being drawn in the part editor (ADR 018): 64x64 colours as 0xAARRGGBB, with undo and
 * redo by stroke. Only pixels on a face of the layout can be painted; the rest the game never reads.
 */
public final class PixelCanvas {
    public static final int UNDO_DEPTH = 64;
    private static final int SIZE = SkinLayout.SIZE;

    private int[] pixels;
    private final Deque<int[]> undo = new ArrayDeque<>();
    private final Deque<int[]> redo = new ArrayDeque<>();
    private boolean mirror;

    private PixelCanvas(int[] pixels) {
        this.pixels = pixels;
    }

    public static PixelCanvas blank() {
        return new PixelCanvas(new int[SIZE * SIZE]);
    }

    public static PixelCanvas fromRgba(byte[] rgba) {
        byte[] bytes = PartPixels.canonical(rgba);
        int[] pixels = new int[SIZE * SIZE];
        for (int i = 0; i < pixels.length; i++) {
            int at = i * 4;
            pixels[i] = (bytes[at + 3] & 0xFF) << 24 | (bytes[at] & 0xFF) << 16
                    | (bytes[at + 1] & 0xFF) << 8 | (bytes[at + 2] & 0xFF);
        }
        return new PixelCanvas(pixels);
    }

    public byte[] toRgba() {
        byte[] rgba = new byte[PartPixels.BYTES];
        for (int i = 0; i < pixels.length; i++) {
            int colour = pixels[i];
            int at = i * 4;
            rgba[at] = (byte) (colour >> 16);
            rgba[at + 1] = (byte) (colour >> 8);
            rgba[at + 2] = (byte) colour;
            rgba[at + 3] = (byte) (colour >>> 24);
        }
        return PartPixels.canonical(rgba);
    }

    public int get(int x, int y) {
        return inside(x, y) ? pixels[y * SIZE + x] : 0;
    }

    public boolean mirror() {
        return mirror;
    }

    /** When on, every pencil mark and fill is repeated on the other side of the body. */
    public void setMirror(boolean on) {
        mirror = on;
    }

    /** Starts a stroke: everything painted until the next one is undone together. */
    public void beginStroke() {
        remember();
    }

    /** Paints one pixel (and its mirror) as part of the current stroke; 0 erases. */
    public void paint(int x, int y, int colour) {
        set(x, y, colour);
        if (mirror) {
            int[] other = SkinLayout.mirror(x, y);
            if (other != null) {
                set(other[0], other[1], colour);
            }
        }
    }

    /** Fills the touching pixels of the same colour, never past the edge of the face it starts in. */
    public void fill(int x, int y, int colour) {
        if (SkinLayout.faceAt(x, y).isEmpty()) {
            return;
        }
        remember();
        flood(x, y, colour);
        if (mirror) {
            int[] other = SkinLayout.mirror(x, y);
            if (other != null) {
                flood(other[0], other[1], colour);
            }
        }
    }

    public boolean undo() {
        if (undo.isEmpty()) {
            return false;
        }
        redo.push(pixels);
        pixels = undo.pop();
        return true;
    }

    public boolean redo() {
        if (redo.isEmpty()) {
            return false;
        }
        undo.push(pixels);
        pixels = redo.pop();
        return true;
    }

    private void remember() {
        undo.push(pixels.clone());
        while (undo.size() > UNDO_DEPTH) {
            undo.removeLast();
        }
        redo.clear();
    }

    private void set(int x, int y, int colour) {
        if (inside(x, y) && SkinLayout.faceAt(x, y).isPresent()) {
            // Invisible colour is no colour: keeps the part's name the same as what is seen.
            pixels[y * SIZE + x] = (colour >>> 24) == 0 ? 0 : colour;
        }
    }

    private void flood(int x, int y, int colour) {
        SkinLayout.Face face = SkinLayout.faceAt(x, y).orElseThrow();
        int target = get(x, y);
        int paint = (colour >>> 24) == 0 ? 0 : colour;
        if (target == paint) {
            return;
        }
        Deque<int[]> todo = new ArrayDeque<>();
        todo.push(new int[] {x, y});
        while (!todo.isEmpty()) {
            int[] at = todo.pop();
            if (!face.contains(at[0], at[1]) || get(at[0], at[1]) != target) {
                continue;
            }
            pixels[at[1] * SIZE + at[0]] = paint;
            todo.push(new int[] {at[0] + 1, at[1]});
            todo.push(new int[] {at[0] - 1, at[1]});
            todo.push(new int[] {at[0], at[1] + 1});
            todo.push(new int[] {at[0], at[1] - 1});
        }
    }

    private static boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < SIZE && y < SIZE;
    }
}
