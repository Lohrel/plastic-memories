package dev.lohrel.plasticmemories.appearance;

import dev.lohrel.plasticmemories.npc.ChestArea;
import dev.lohrel.plasticmemories.npc.FaceArea;
import dev.lohrel.plasticmemories.npc.NpcExpression;
import dev.lohrel.plasticmemories.npc.PartPixels;
import dev.lohrel.plasticmemories.npc.Picture;
import dev.lohrel.plasticmemories.npc.SkinLayout;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The picture being drawn in the part editor (ADR 018): 64x64 colours as 0xAARRGGBB, with undo and
 * redo by stroke. Only pixels on a face of the layout can be painted (the rest the game never reads),
 * and while a rectangle is selected, only pixels inside it.
 */
public final class PixelCanvas {
    public static final int UNDO_DEPTH = 64;
    private static final int SIZE = SkinLayout.SIZE;
    private static final List<NpcExpression> EXPRESSIONS = List.of(
            NpcExpression.CLOSED, NpcExpression.HAPPY, NpcExpression.SAD, NpcExpression.ANGRY);

    private int[] pixels;
    /**
     * Which chest blocks (ChestArea) the player has painted. The others follow the torso: refilled
     * after every change, and saved empty so the game keeps filling them from the torso.
     */
    private boolean[] chestPainted = new boolean[ChestArea.BLOCKS];
    /**
     * On the eyes layer, which expression faces (FaceArea) the player has painted; the others follow
     * the eyes the same way. Indexed by expression ordinal; NEUTRAL (0) is unused.
     */
    private boolean[] facePainted = new boolean[NpcExpression.values().length];
    private boolean eyesLayer;
    private final Deque<Snapshot> undo = new ArrayDeque<>();
    private final Deque<Snapshot> redo = new ArrayDeque<>();

    private record Snapshot(int[] pixels, boolean[] chestPainted, boolean[] facePainted) {
    }
    private boolean mirror;
    /** {x0, y0, x1, y1}, inclusive; while set, nothing outside it is painted. Null for none. */
    private int[] selection;
    /** Where paint may go (a slot's area, ADR 032 §9); null for anywhere on the model. */
    private Area area;

    /** A part of the layout, pixel by pixel. */
    @FunctionalInterface
    public interface Area {
        boolean allows(int x, int y);
    }
    /** Pixels already shaded in this stroke, so going over them again does not shade them twice. */
    private final Set<Integer> touched = new HashSet<>();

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

    /** The part as saved: chest blocks nobody painted are left empty, to keep following the torso. */
    public byte[] toRgba() {
        int[] saved = pixels.clone();
        for (int block = 0; block < ChestArea.BLOCKS; block++) {
            if (!chestPainted[block]) {
                ChestArea.clear(view(saved), block);
            }
        }
        if (eyesLayer) {
            for (NpcExpression expression : EXPRESSIONS) {
                if (!facePainted[expression.ordinal()]) {
                    FaceArea.clearBlock(view(saved), expression);
                }
            }
        }
        byte[] rgba = new byte[PartPixels.BYTES];
        for (int i = 0; i < saved.length; i++) {
            int colour = saved[i];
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
        touched.clear();
    }

    /** Selects the rectangle between two corners, in any order; painting stays inside it until deselected. */
    public void select(int x0, int y0, int x1, int y1) {
        selection = new int[] {
                Math.clamp(Math.min(x0, x1), 0, SIZE - 1), Math.clamp(Math.min(y0, y1), 0, SIZE - 1),
                Math.clamp(Math.max(x0, x1), 0, SIZE - 1), Math.clamp(Math.max(y0, y1), 0, SIZE - 1)};
    }

    /** Paint, fill and the selection's fill and erase stay inside it from now on; null lifts it. */
    public void setArea(Area paintable) {
        area = paintable;
    }

    public void deselect() {
        selection = null;
    }

    /** {x0, y0, x1, y1} inclusive, or null. */
    public int[] selection() {
        return selection == null ? null : selection.clone();
    }

    /** Paints the colour over every pixel of the selection that is on a face; one undo step. */
    public void fillSelection(int colour) {
        if (selection == null) {
            return;
        }
        remember();
        for (int y = selection[1]; y <= selection[3]; y++) {
            for (int x = selection[0]; x <= selection[2]; x++) {
                set(x, y, colour);
            }
        }
        followSources();
    }

    public void eraseSelection() {
        fillSelection(0);
    }

    /**
     * One dab of the brush at (x, y), and its mirror, as part of the current stroke. The colour is
     * what NORMAL and DITHER paint (0 erases); LIGHTEN and DARKEN shade what is there.
     */
    public void brush(int x, int y, int colour, Brush brush) {
        for (int[] point : brush.footprint(x, y)) {
            dab(point[0], point[1], colour, brush.mode());
            if (mirror) {
                int[] other = SkinLayout.mirror(point[0], point[1]);
                if (other != null) {
                    dab(other[0], other[1], colour, brush.mode());
                }
            }
        }
        followSources();
    }

    private void dab(int x, int y, int colour, Brush.Mode mode) {
        if (!inside(x, y)) {
            return;
        }
        int existing = get(x, y);
        switch (mode) {
            case NORMAL -> set(x, y, colour);
            case DITHER -> {
                if ((x + y) % 2 == 0) {
                    set(x, y, colour);
                }
            }
            case LIGHTEN, DARKEN -> {
                if ((existing >>> 24) != 0 && touched.add(y * SIZE + x)) {
                    set(x, y, mode == Brush.Mode.LIGHTEN ? ColourMath.lighten(existing) : ColourMath.darken(existing));
                }
            }
        }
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
        followSources();
    }

    /**
     * Fills the touching pixels of the same colour, never past the edge of the face it starts in, nor
     * outside the selection.
     */
    public void fill(int x, int y, int colour) {
        if (SkinLayout.faceAt(x, y).isEmpty() || !selected(x, y)) {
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
        followSources();
    }

    /** Hands the whole chest back to the torso (ChestArea), as one undo step. */
    public void refitChest() {
        remember();
        chestPainted = new boolean[ChestArea.BLOCKS];
        followSources();
    }

    /**
     * Whether this is the eyes layer: then its expression faces (FaceArea) follow the eyes unless
     * painted, as the game makes them from the eyes. Set before {@link #adoptDerivedAreas()}.
     */
    public void setEyesLayer(boolean eyes) {
        // Only the flag: refilling here, before adoptDerivedAreas has seen what was drawn by hand,
        // would overwrite it.
        eyesLayer = eyes;
    }

    public boolean facePainted(NpcExpression expression) {
        return facePainted[expression.ordinal()];
    }

    /**
     * As a drawing opens: a chest block or (on the eyes layer) an expression face drawn differently from
     * what the game would make is the player's and kept; an empty one, or one that is just what the game
     * would make, follows its source from now on. Not an undo step.
     */
    public void adoptDerivedAreas() {
        int[] fitted = pixels.clone();
        ChestArea.fit(view(fitted));
        for (int block = 0; block < ChestArea.BLOCKS; block++) {
            chestPainted[block] = !ChestArea.empty(view(pixels), block)
                    && !sameArea(pixels, fitted, ChestArea.LEFT, ChestArea.TOP + 8 * block);
        }
        if (eyesLayer) {
            for (NpcExpression expression : EXPRESSIONS) {
                int[] made = pixels.clone();
                FaceArea.fillFromEyes(view(made), expression);
                facePainted[expression.ordinal()] = !FaceArea.blockEmpty(view(pixels), expression)
                        && !sameArea(pixels, made, expression.blockX(), 0);
            }
        }
        followSources();
    }

    private static boolean sameArea(int[] one, int[] other, int left, int top) {
        for (int y = top; y < top + 8; y++) {
            for (int x = left; x < left + 8; x++) {
                if (one[y * SIZE + x] != other[y * SIZE + x]) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Whether the player painted this chest block (ChestArea.blockAt), or it follows the torso. */
    public boolean chestPainted(int block) {
        return chestPainted[block];
    }

    /**
     * Refills what nobody painted from where the game takes it: chest blocks from the torso and, on
     * the eyes layer, expression faces from the eyes. One painted and then erased to nothing follows
     * again: the game would fill it anyway.
     */
    private void followSources() {
        for (int block = 0; block < ChestArea.BLOCKS; block++) {
            if (chestPainted[block] && ChestArea.empty(view(pixels), block)) {
                chestPainted[block] = false;
            }
            if (!chestPainted[block]) {
                ChestArea.fit(view(pixels), block);
            }
        }
        if (!eyesLayer) {
            return;
        }
        for (NpcExpression expression : EXPRESSIONS) {
            if (facePainted[expression.ordinal()] && FaceArea.blockEmpty(view(pixels), expression)) {
                facePainted[expression.ordinal()] = false;
            }
            if (!facePainted[expression.ordinal()]) {
                FaceArea.fillFromEyes(view(pixels), expression);
            }
        }
    }

    /** Writes straight to the pixels: the chest area is always inside the layout, whatever is selected. */
    private static Picture view(int[] target) {
        return new Picture() {
            @Override
            public int get(int x, int y) {
                return target[y * SIZE + x];
            }

            @Override
            public void set(int x, int y, int value) {
                target[y * SIZE + x] = (value >>> 24) == 0 ? 0 : value;
            }
        };
    }

    public boolean undo() {
        if (undo.isEmpty()) {
            return false;
        }
        redo.push(snapshot());
        restore(undo.pop());
        return true;
    }

    public boolean redo() {
        if (redo.isEmpty()) {
            return false;
        }
        undo.push(snapshot());
        restore(redo.pop());
        return true;
    }

    private Snapshot snapshot() {
        return new Snapshot(pixels.clone(), chestPainted.clone(), facePainted.clone());
    }

    private void restore(Snapshot snapshot) {
        pixels = snapshot.pixels();
        chestPainted = snapshot.chestPainted();
        facePainted = snapshot.facePainted();
    }

    private void remember() {
        undo.push(snapshot());
        while (undo.size() > UNDO_DEPTH) {
            undo.removeLast();
        }
        redo.clear();
    }

    private boolean selected(int x, int y) {
        return (area == null || area.allows(x, y)) && inSelection(x, y);
    }

    private boolean inSelection(int x, int y) {
        return selection == null
                || (x >= selection[0] && x <= selection[2] && y >= selection[1] && y <= selection[3]);
    }

    private void set(int x, int y, int colour) {
        // Erasing is never kept out by the area: an older drawing's stray pixels can still be taken away.
        boolean allowed = (colour >>> 24) == 0 ? inSelection(x, y) : selected(x, y);
        if (inside(x, y) && allowed && SkinLayout.faceAt(x, y).isPresent()) {
            // Invisible colour is no colour: keeps the part's name the same as what is seen.
            pixels[y * SIZE + x] = (colour >>> 24) == 0 ? 0 : colour;
            markPainted(x, y);
        }
    }

    /** A pixel painted inside a chest block or an expression face makes that block the player's. */
    private void markPainted(int x, int y) {
        int block = ChestArea.blockAt(x, y);
        if (block >= 0) {
            chestPainted[block] = true;
        }
        NpcExpression face = FaceArea.blockAt(x, y);
        if (face != null) {
            facePainted[face.ordinal()] = true;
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
            if (!face.contains(at[0], at[1]) || !selected(at[0], at[1]) || get(at[0], at[1]) != target) {
                continue;
            }
            pixels[at[1] * SIZE + at[0]] = paint;
            markPainted(at[0], at[1]);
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
