package dev.lohrel.plasticmemories.appearance;

import dev.lohrel.plasticmemories.npc.SkinLayout;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * An imported skin being sorted into layers (ADR 020): which layer owns each pixel, starting from the
 * first guess, and the tools that move pixels between layers. Colours never change; the skin layer's
 * holes are filled with the skin tone wherever another layer owns a pixel of the body.
 */
public final class LayerSorting {
    public static final int UNDO_DEPTH = 64;
    private static final int SIZE = SkinLayout.SIZE;
    /** Pixels on the model's inner boxes: the body, which the skin layer covers without holes. */
    private static final boolean[] BODY = new boolean[SIZE * SIZE];
    /** Pixels on any face the model reads; everything else in a skin is dropped. */
    private static final boolean[] MODEL = new boolean[SIZE * SIZE];

    static {
        for (SkinLayout.Face face : SkinLayout.FACES) {
            boolean body = SkinImport.inner(face.box());
            boolean model = !face.box().flat();
            for (int y = face.y(); y < face.y() + face.height(); y++) {
                for (int x = face.x(); x < face.x() + face.width(); x++) {
                    BODY[y * SIZE + x] |= body;
                    MODEL[y * SIZE + x] |= model;
                }
            }
        }
    }

    private final int[] source;
    private SkinImport.Layer[] owners;
    private int tone;
    private final Deque<State> undo = new ArrayDeque<>();
    private final Deque<State> redo = new ArrayDeque<>();

    private record State(SkinImport.Layer[] owners, int tone) {
    }

    private int[] underclothes = new int[SIZE * SIZE];

    /** @param skin a 64x64 skin in our wide layout (old and slim skins already read into it) */
    public LayerSorting(int[] skin) {
        source = new int[SIZE * SIZE];
        for (int i = 0; i < source.length; i++) {
            source[i] = MODEL[i] ? skin[i] : 0;
        }
        tone = SkinImport.skinTone(source);
        owners = SkinImport.firstSplit(source, tone);
    }

    public int tone() {
        return tone;
    }

    public int source(int x, int y) {
        return source[y * SIZE + x];
    }

    /** Which layer owns this pixel, or null where the skin is clear. */
    public SkinImport.Layer owner(int x, int y) {
        return owners[y * SIZE + x];
    }

    /** The underclothes the body wears (SkinImport.underclothes); none until given. */
    public void setUnderclothes(int[] template) {
        underclothes = template.clone();
    }

    /**
     * One layer as a part: its own pixels; for the skin, the tone wherever the body is not its own, and
     * the underclothes over it, so taking every item off never shows more than a swimsuit (ADR 017).
     */
    public int[] layer(SkinImport.Layer layer) {
        int[] pixels = new int[SIZE * SIZE];
        for (int i = 0; i < pixels.length; i++) {
            if (owners[i] == layer) {
                pixels[i] = source[i];
            } else if (layer == SkinImport.Layer.SKIN && BODY[i]) {
                pixels[i] = tone;
            }
            // Over the skin's own pixels too (a bare skin, a bikini smaller than these): every body keeps
            // underclothes (ADR 017); the player can touch the edges up in the drawing editor.
            if (layer == SkinImport.Layer.SKIN && (underclothes[i] >>> 24) != 0) {
                pixels[i] = underclothes[i];
            }
        }
        return pixels;
    }

    /** Starts a brush stroke: what it moves is undone together. */
    public void beginStroke() {
        remember();
    }

    /** Moves one pixel to a layer, as part of the current stroke; a clear pixel has nothing to move. */
    public void assign(int x, int y, SkinImport.Layer layer) {
        if (inside(x, y) && owners[y * SIZE + x] != null) {
            owners[y * SIZE + x] = layer;
        }
    }

    /** Moves the touching pixels of the clicked colour, within its face, in one step. */
    public void wand(int x, int y, SkinImport.Layer layer) {
        if (!inside(x, y) || owners[y * SIZE + x] == null) {
            return;
        }
        SkinLayout.Face face = SkinLayout.faceAt(x, y).orElse(null);
        if (face == null) {
            return;
        }
        remember();
        int colour = source[y * SIZE + x];
        boolean[] seen = new boolean[SIZE * SIZE];
        Deque<int[]> todo = new ArrayDeque<>();
        todo.push(new int[] {x, y});
        while (!todo.isEmpty()) {
            int[] at = todo.pop();
            int i = at[1] * SIZE + at[0];
            if (!face.contains(at[0], at[1]) || seen[i] || owners[i] == null || source[i] != colour) {
                continue;
            }
            seen[i] = true;
            owners[i] = layer;
            todo.push(new int[] {at[0] + 1, at[1]});
            todo.push(new int[] {at[0] - 1, at[1]});
            todo.push(new int[] {at[0], at[1] + 1});
            todo.push(new int[] {at[0], at[1] - 1});
        }
    }

    /** Moves every pixel in the rectangle (corners in any order) in one step. */
    public void assignRect(int x0, int y0, int x1, int y1, SkinImport.Layer layer) {
        remember();
        for (int y = Math.max(0, Math.min(y0, y1)); y <= Math.min(SIZE - 1, Math.max(y0, y1)); y++) {
            for (int x = Math.max(0, Math.min(x0, x1)); x <= Math.min(SIZE - 1, Math.max(x0, x1)); x++) {
                assign(x, y, layer);
            }
        }
    }

    /** A new skin tone, taken from a pixel: the skin layer's holes are filled with it. */
    public void setTone(int argb) {
        if ((argb >>> 24) == 0) {
            return;
        }
        remember();
        tone = argb | 0xFF000000;
    }

    public boolean undo() {
        if (undo.isEmpty()) {
            return false;
        }
        redo.push(new State(owners.clone(), tone));
        restore(undo.pop());
        return true;
    }

    public boolean redo() {
        if (redo.isEmpty()) {
            return false;
        }
        undo.push(new State(owners.clone(), tone));
        restore(redo.pop());
        return true;
    }

    private void restore(State state) {
        owners = state.owners();
        tone = state.tone();
    }

    private void remember() {
        undo.push(new State(owners.clone(), tone));
        while (undo.size() > UNDO_DEPTH) {
            undo.removeLast();
        }
        redo.clear();
    }

    private static boolean inside(int x, int y) {
        return x >= 0 && y >= 0 && x < SIZE && y < SIZE;
    }
}
