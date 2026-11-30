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
        canvas.paint(1, 17, RED);
        canvas.fill(2, 18, RED);

        assertEquals(0, canvas.get(1, 17));
        assertEquals(0, canvas.get(2, 18));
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

    private static final Brush PEN = new Brush(1, Brush.Shape.SQUARE, Brush.Mode.NORMAL);

    @Test
    void aBigBrushPaintsItsFootprint() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.brush(10, 10, RED, new Brush(3, Brush.Shape.SQUARE, Brush.Mode.NORMAL));

        assertEquals(RED, canvas.get(9, 9));
        assertEquals(RED, canvas.get(11, 11));
    }

    /** Going over the same pixel twice in one stroke shades it once, not twice. */
    @Test
    void darkeningWorksOncePerStroke() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(10, 10, 0xFF808080);
        Brush darken = new Brush(1, Brush.Shape.SQUARE, Brush.Mode.DARKEN);
        canvas.beginStroke();
        canvas.brush(10, 10, RED, darken);
        canvas.brush(10, 10, RED, darken);

        assertEquals(ColourMath.darken(0xFF808080), canvas.get(10, 10));
    }

    @Test
    void shadingLeavesClearPixelsClear() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.brush(10, 10, RED, new Brush(1, Brush.Shape.SQUARE, Brush.Mode.LIGHTEN));

        assertEquals(0, canvas.get(10, 10));
    }

    @Test
    void ditherPaintsEveryOtherPixel() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.brush(10, 10, RED, new Brush(2, Brush.Shape.SQUARE, Brush.Mode.DITHER));

        assertEquals(RED, canvas.get(10, 10));
        assertEquals(0, canvas.get(11, 10));
        assertEquals(RED, canvas.get(11, 11));
    }

    @Test
    void withASelectionNothingOutsideItIsPainted() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.select(9, 9, 10, 10);
        canvas.beginStroke();
        canvas.brush(10, 10, RED, new Brush(4, Brush.Shape.SQUARE, Brush.Mode.NORMAL));

        assertEquals(RED, canvas.get(9, 9));
        assertEquals(RED, canvas.get(10, 10));
        assertEquals(0, canvas.get(11, 10));
        assertEquals(0, canvas.get(8, 9));
    }

    @Test
    void fillStaysInsideTheSelection() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.select(12, 12, 8, 8);
        canvas.fill(10, 10, RED);

        assertEquals(RED, canvas.get(12, 12));
        assertEquals(0, canvas.get(13, 12));
    }

    @Test
    void aSelectionCanBeFilledAndErasedInOneGo() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.select(8, 8, 11, 9);
        canvas.fillSelection(BLUE);

        assertEquals(BLUE, canvas.get(8, 8));
        assertEquals(BLUE, canvas.get(11, 9));
        assertEquals(0, canvas.get(12, 9));
        // A selection may reach across faces (here into the side of the head): it paints each.
        canvas.select(6, 8, 9, 8);
        canvas.fillSelection(RED);
        assertEquals(RED, canvas.get(6, 8));

        canvas.eraseSelection();
        assertEquals(0, canvas.get(8, 8));
        assertEquals(BLUE, canvas.get(8, 9));
        assertTrue(canvas.undo());
        assertEquals(RED, canvas.get(8, 8));
    }

    @Test
    void deselectingLetsThePencilGoAnywhereAgain() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.select(8, 8, 8, 8);
        canvas.deselect();
        canvas.beginStroke();
        canvas.brush(20, 20, RED, PEN);

        assertEquals(RED, canvas.get(20, 20));
        assertEquals(null, canvas.selection());
    }

    /** Refitting redraws the chest from the torso at double size, and can be undone. */
    @Test
    void theChestCanBeRefittedFromTheTorso() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(20, 21, RED);
        canvas.paint(56, 16, BLUE);

        canvas.refitChest();

        assertEquals(RED, canvas.get(56, 16));
        assertEquals(RED, canvas.get(57, 16));
        assertTrue(canvas.undo());
        assertEquals(BLUE, canvas.get(56, 16));
    }

    @Test
    void anEmptyChestIsFilledWhenADrawingOpens() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(20, 21, RED);
        byte[] saved = canvas.toRgba();

        PixelCanvas opened = PixelCanvas.fromRgba(saved);
        opened.adoptDerivedAreas();

        assertEquals(RED, opened.get(56, 16));
        assertFalse(opened.undo());
    }

    /** With the mirror on, a pixel whose mirror is itself (never on this layout) or one hit twice is shaded once. */
    @Test
    void mirroredShadingIsStillOncePerPixel() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(8, 8, 0xFF808080);
        canvas.paint(15, 8, 0xFF808080);
        canvas.setMirror(true);
        canvas.beginStroke();
        Brush darken = new Brush(1, Brush.Shape.SQUARE, Brush.Mode.DARKEN);
        canvas.brush(8, 8, RED, darken);
        canvas.brush(15, 8, RED, darken);

        assertEquals(ColourMath.darken(0xFF808080), canvas.get(8, 8));
        assertEquals(ColourMath.darken(0xFF808080), canvas.get(15, 8));
    }

    @Test
    void fillingASelectionIsOneUndoStep() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.select(8, 8, 15, 15);
        canvas.fillSelection(RED);

        assertTrue(canvas.undo());
        assertEquals(0, canvas.get(8, 8));
        assertEquals(0, canvas.get(15, 15));
        assertFalse(canvas.undo());
    }

    /** An untouched chest keeps following the torso: recolouring the clothes recolours the chest. */
    @Test
    void anUntouchedChestFollowsTheTorso() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(20, 21, RED);
        canvas.adoptDerivedAreas();

        canvas.fill(20, 21, BLUE);

        assertEquals(BLUE, canvas.get(56, 16));
    }

    /** It is saved empty, so the game keeps filling it from whatever the torso is then. */
    @Test
    void anUntouchedChestIsSavedEmpty() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(20, 21, RED);
        canvas.adoptDerivedAreas();

        byte[] saved = canvas.toRgba();

        assertEquals(0, saved[(16 * 64 + 56) * 4 + 3]);
    }

    /** A half the player painted is theirs: it no longer follows the torso and is saved as drawn. */
    @Test
    void aPaintedChestHalfStaysAsPainted() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(20, 21, RED);
        canvas.adoptDerivedAreas();
        canvas.beginStroke();
        canvas.paint(57, 17, BLUE);

        canvas.fill(20, 21, 0xFF00FF00);

        assertEquals(RED, canvas.get(56, 16));
        assertEquals(BLUE, PixelCanvas.fromRgba(canvas.toRgba()).get(57, 17));
    }

    @Test
    void undoGivesBackWhetherTheChestWasPainted() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(20, 21, RED);
        canvas.adoptDerivedAreas();
        canvas.beginStroke();
        canvas.paint(57, 17, BLUE);
        canvas.undo();

        canvas.fill(20, 21, 0xFF00FF00);

        assertEquals(0xFF00FF00, canvas.get(56, 16));
    }

    /** Erasing a chest half entirely hands it back to the torso, as the game would anyway. */
    @Test
    void anErasedChestHalfFollowsTheTorsoAgain() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(20, 21, RED);
        canvas.adoptDerivedAreas();
        canvas.select(56, 16, 63, 23);
        canvas.eraseSelection();
        canvas.deselect();

        assertFalse(canvas.chestPainted(0));
        assertEquals(RED, canvas.get(56, 16));
    }

    /** On the eyes layer, unpainted expression faces follow the eyes, like the chest follows the torso. */
    @Test
    void theEyesLayersExpressionsFollowTheEyes() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.setEyesLayer(true);
        canvas.beginStroke();
        canvas.paint(9, 12, BLUE);

        // Closed block (0, 0): the face's (9, 12) is the block's (1, 4).
        assertEquals(dev.lohrel.plasticmemories.npc.FaceArea.LASH, canvas.get(1, 4));
        assertEquals(0, canvas.toRgba()[(4 * 64 + 1) * 4 + 3]);
    }

    @Test
    void onOtherLayersExpressionFacesStayEmptyUntilDrawn() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(9, 12, BLUE);

        assertEquals(0, canvas.get(1, 4));
    }

    /** Reopening a part keeps everything drawn by hand: the chest and, on the eyes layer, the faces. */
    @Test
    void reopeningAPartKeepsWhatWasDrawnByHand() {
        PixelCanvas drawn = PixelCanvas.blank();
        drawn.setEyesLayer(true);
        drawn.adoptDerivedAreas();
        drawn.beginStroke();
        drawn.paint(9, 12, BLUE);
        drawn.paint(20, 21, RED);
        drawn.paint(57, 17, 0xFF00FF00);   // chest, by hand
        drawn.paint(25, 3, 0xFFFFFF00);    // happy face, by hand
        byte[] saved = drawn.toRgba();

        PixelCanvas reopened = PixelCanvas.fromRgba(saved);
        reopened.setEyesLayer(true);
        reopened.adoptDerivedAreas();

        assertEquals(0xFF00FF00, reopened.get(57, 17));
        assertEquals(0xFFFFFF00, reopened.get(25, 3));
        assertTrue(reopened.chestPainted(0));
        assertTrue(reopened.facePainted(dev.lohrel.plasticmemories.npc.NpcExpression.HAPPY));
        assertEquals(0xFFFFFF00, PixelCanvas.fromRgba(reopened.toRgba()).get(25, 3));
    }

    /** Drawing for a slot paints only its area (ADR 032 §9): a top never reaches the legs. */
    @Test
    void paintingStaysInsideTheArea() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.setArea((x, y) -> SlotArea.allows(ItemKind.TOP, x, y));

        canvas.beginStroke();
        canvas.paint(22, 24, 0xFFFF0000);
        canvas.paint(5, 20, 0xFFFF0000);
        canvas.fill(6, 22, 0xFF00FF00);
        canvas.select(0, 16, 63, 31);
        canvas.fillSelection(0xFF0000FF);

        assertEquals(0xFF0000FF, canvas.get(22, 24), "the torso takes paint");
        assertEquals(0, canvas.get(5, 20), "the leg does not");
        assertEquals(0, canvas.get(6, 22));

        canvas.deselect();
        canvas.setArea(null);
        canvas.beginStroke();
        canvas.paint(5, 20, 0xFFFF0000);
        assertEquals(0xFFFF0000, canvas.get(5, 20), "paint anywhere");
    }

    /** Erasing is never kept out: pixels an older drawing has outside the area can still be taken away. */
    @Test
    void erasingWorksOutsideTheArea() {
        PixelCanvas canvas = PixelCanvas.blank();
        canvas.beginStroke();
        canvas.paint(5, 20, 0xFFFF0000);
        canvas.setArea((x, y) -> SlotArea.allows(ItemKind.TOP, x, y));

        canvas.beginStroke();
        canvas.paint(5, 20, 0);

        assertEquals(0, canvas.get(5, 20));
    }
}
