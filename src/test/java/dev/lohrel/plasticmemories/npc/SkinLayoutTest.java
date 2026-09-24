package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

final class SkinLayoutTest {
    @Test
    void everyPixelKnowsWhichFaceItIsOn() {
        assertEquals("Head, front", SkinLayout.faceAt(10, 10).orElseThrow().label());
        assertEquals("Right arm, right side", SkinLayout.faceAt(41, 22).orElseThrow().label());
        assertEquals("Left trouser, back", SkinLayout.faceAt(13, 60).orElseThrow().label());
        // The corners of the layout draw nothing.
        assertTrue(SkinLayout.faceAt(1, 17).isEmpty());
        assertTrue(SkinLayout.faceAt(13, 17).isEmpty());
        assertEquals("Face (closed), front", SkinLayout.faceAt(0, 0).orElseThrow().label());
        assertEquals("Chest right, front", SkinLayout.faceAt(60, 20).orElseThrow().label());
    }

    @Test
    void theMirrorFlipsAcrossTheMiddleOfTheHeadAndTorso() {
        assertArrayEquals(new int[] {15, 8}, SkinLayout.mirror(8, 8));
        // The torso's right side becomes its left side, read from the other edge.
        assertArrayEquals(new int[] {31, 20}, SkinLayout.mirror(16, 20));
    }

    @Test
    void theMirrorSwapsLeftAndRightLimbs() {
        // Right arm front, first column -> left arm front, last column.
        assertArrayEquals(new int[] {39, 52}, SkinLayout.mirror(44, 20));
        // Right arm's outer side -> left arm's outer side.
        assertArrayEquals(new int[] {43, 52}, SkinLayout.mirror(40, 20));
        // Right leg front -> left leg front.
        assertArrayEquals(new int[] {23, 52}, SkinLayout.mirror(4, 20));
    }

    @Test
    void mirroringTwiceComesBack() {
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                int[] once = SkinLayout.mirror(x, y);
                if (once != null) {
                    assertArrayEquals(new int[] {x, y}, SkinLayout.mirror(once[0], once[1]), x + "," + y);
                }
            }
        }
        assertNull(SkinLayout.mirror(1, 17));
        // An expression's face mirrors within itself, like the face.
        assertArrayEquals(new int[] {7, 3}, SkinLayout.mirror(0, 3));
    }

    /** The columns a slim NPC never shows: those the game drops when it narrows the arms. */
    @Test
    void slimArmsLeaveOneColumnOfEachArmFaceUnused() {
        assertTrue(SkinLayout.unusedWhenSlim(47, 20));
        assertTrue(SkinLayout.unusedWhenSlim(52, 20));
        assertTrue(SkinLayout.unusedWhenSlim(47, 16));
        assertTrue(SkinLayout.unusedWhenSlim(51, 16));
        assertFalse(SkinLayout.unusedWhenSlim(44, 20));
        assertFalse(SkinLayout.unusedWhenSlim(10, 10));
    }

    /** The editor greys out exactly the arm pixels the game drops when it narrows the arms. */
    @Test
    void theGreyedColumnsAreTheOnesTheGameDrops() {
        for (int[] area : SkinLayout.armAreas()) {
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    boolean kept = false;
                    for (int[] move : SkinLayout.slimMoves()) {
                        kept |= x >= move[0] && x < move[0] + move[2] && y >= move[3] && y < move[3] + move[4];
                    }
                    int px = area[0] + x;
                    int py = area[1] + y;
                    if (SkinLayout.faceAt(px, py).isPresent()) {
                        assertEquals(!kept, SkinLayout.unusedWhenSlim(px, py), px + "," + py);
                    }
                }
            }
        }
    }

    /** The two halves of the chest mirror each other, as seen from the front. */
    @Test
    void theChestHalvesMirrorEachOther() {
        assertArrayEquals(new int[] {63, 24}, SkinLayout.mirror(56, 16));
        assertArrayEquals(new int[] {56, 47}, SkinLayout.mirror(63, 39));
    }
}
