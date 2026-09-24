package dev.lohrel.plasticmemories.appearance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.npc.PartPixels;
import org.junit.jupiter.api.Test;

final class PixelCanvasTest {
    private static final int RED = 0xFFFF0000;
    private static final int BLUE = 0xFF0000FF;

    @Test
    void aStrokeCanBeUndoneAndRedone() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(10, 10, RED);
        canvas.paint(11, 10, RED);

        assertTrue(canvas.undo());
        assertEquals(0, canvas.get(10, 10));
        assertEquals(0, canvas.get(11, 10));
        assertTrue(canvas.redo());
        assertEquals(RED, canvas.get(11, 10));
        assertFalse(canvas.redo());
    }

    @Test
    void aNewStrokeForgetsWhatCouldBeRedone() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(10, 10, RED);
        canvas.undo();
        canvas.beginStroke();
        canvas.paint(12, 10, BLUE);

        assertFalse(canvas.redo());
    }

    /** Filling the face does not leak into the side of the head next to it. */
    @Test
    void fillStaysInsideTheFaceItStartsIn() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.fill(10, 10, RED);

        assertEquals(RED, canvas.get(8, 8));
        assertEquals(RED, canvas.get(15, 15));
        assertEquals(0, canvas.get(7, 10));
        assertEquals(0, canvas.get(16, 10));
    }

    @Test
    void fillOnlyCoversTheTouchingColour() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        for (int y = 8; y < 16; y++) {
            canvas.paint(12, y, BLUE);
        }
        canvas.fill(9, 9, RED);

        assertEquals(RED, canvas.get(11, 12));
        assertEquals(BLUE, canvas.get(12, 12));
        assertEquals(0, canvas.get(13, 12));
    }

    @Test
    void theMirrorPaintsBothSides() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.setMirror(true);
        canvas.beginStroke();
        canvas.paint(44, 20, RED);

        assertEquals(RED, canvas.get(39, 52));
    }

    @Test
    void outsideTheLayoutNothingIsPainted() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(0, 0, RED);
        canvas.fill(1, 1, RED);

        assertEquals(0, canvas.get(0, 0));
        assertEquals(0, canvas.get(1, 1));
    }

    @Test
    void pixelsGoToAndFromThePartFormat() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(10, 10, 0x80112233);

        byte[] rgba = canvas.toRgba();
        assertEquals(PartPixels.BYTES, rgba.length);
        int at = (10 * 64 + 10) * 4;
        assertEquals(0x11, rgba[at]);
        assertEquals(0x22, rgba[at + 1]);
        assertEquals(0x33, rgba[at + 2]);
        assertEquals((byte) 0x80, rgba[at + 3]);
        assertEquals(0x80112233, PixelCanvas.fromRgba(rgba).get(10, 10));
    }

    @Test
    void undoIsKeptToAFixedDepth() {
        PixelCanvas canvas = PixelCanvas.blank();
        for (int i = 0; i < PixelCanvas.UNDO_DEPTH + 10; i++) {
            canvas.beginStroke();
            canvas.paint(10, 10, 0xFF000000 | i);
        }
        int undone = 0;
        while (canvas.undo()) {
            undone++;
        }
        assertEquals(PixelCanvas.UNDO_DEPTH, undone);
    }
}
