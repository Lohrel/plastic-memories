package dev.lohrel.plasticmemories.npc;

import java.util.ArrayList;
import java.util.List;

/**
 * Expressions as faces (ADR 019): each layer may draw an 8x8 face per expression in the layout's unused
 * top row; showing an expression swaps the layer's face (x 8-15, y 8-15) for it. On the eyes layer an
 * empty one is made from the eyes, so every NPC can blink and smile without anyone drawing it.
 */
public final class FaceArea {
    /** The lash and brow colour of faces made from the eyes: a warm near-black. */
    public static final int LASH = 0xFF2B1E1A;
    private static final int FACE_X = 8;
    private static final int FACE_Y = 8;
    /** Between the face's two middle columns: which end of an eye is the inner one. */
    private static final double FACE_MIDDLE = 11.5;

    private FaceArea() {
    }

    /** Which expression's face a pixel is in, or null. */
    public static NpcExpression blockAt(int x, int y) {
        if (y < 0 || y >= 8) {
            return null;
        }
        for (NpcExpression expression : NpcExpression.values()) {
            if (expression.blockX() >= 0 && x >= expression.blockX() && x < expression.blockX() + 8) {
                return expression;
            }
        }
        return null;
    }

    /**
     * Swaps the layer's face for the expression's: as drawn in its block, or made from the eyes if the
     * block is empty and this is the eyes layer; otherwise the face stays.
     */
    public static void apply(Picture part, NpcExpression expression, boolean eyesLayer) {
        if (expression == NpcExpression.NEUTRAL) {
            return;
        }
        int[] face;
        if (!blockEmpty(part, expression)) {
            face = readBlock(part, expression.blockX(), 0);
        } else if (eyesLayer) {
            face = fromEyes(readBlock(part, FACE_X, FACE_Y), expression);
        } else {
            return;
        }
        writeBlock(part, FACE_X, FACE_Y, face);
    }

    /** Writes the face made from the eyes into the expression's block (the part editor shows it there). */
    public static void fillFromEyes(Picture part, NpcExpression expression) {
        writeBlock(part, expression.blockX(), 0, fromEyes(readBlock(part, FACE_X, FACE_Y), expression));
    }

    public static boolean blockEmpty(Picture part, NpcExpression expression) {
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                if ((part.get(expression.blockX() + x, y) >>> 24) != 0) {
                    return false;
                }
            }
        }
        return true;
    }

    public static void clearBlock(Picture part, NpcExpression expression) {
        writeBlock(part, expression.blockX(), 0, new int[64]);
    }

    /**
     * A face made from the eyes (8x8, row by row). Each eye is a run of columns with eye pixels:
     * closed puts a lash along its lowest row, happy the same a row higher; sad and angry keep the eyes
     * and add a brow two pixels long over them, its inner end up for sad and down for angry.
     */
    static int[] fromEyes(int[] face, NpcExpression expression) {
        int[] top = new int[8];
        int[] bottom = new int[8];
        for (int x = 0; x < 8; x++) {
            top[x] = -1;
            bottom[x] = -1;
            for (int y = 0; y < 8; y++) {
                if ((face[y * 8 + x] >>> 24) != 0) {
                    top[x] = top[x] < 0 ? y : top[x];
                    bottom[x] = y;
                }
            }
        }
        int[] out = expression == NpcExpression.CLOSED || expression == NpcExpression.HAPPY
                ? new int[64] : face.clone();
        for (int[] eye : eyes(top)) {
            int first = eye[0];
            int last = eye[1];
            switch (expression) {
                case CLOSED -> {
                    for (int x = first; x <= last; x++) {
                        put(out, x, bottom[x]);
                    }
                }
                case HAPPY -> {
                    for (int x = first; x <= last; x++) {
                        put(out, x, bottom[x] - 1);
                    }
                }
                case SAD, ANGRY -> {
                    boolean innerIsLast = FACE_X + last < FACE_MIDDLE;
                    int inner = innerIsLast ? last : first;
                    int outer = innerIsLast ? first : last;
                    int brow = Math.min(top[inner], top[outer]);
                    boolean sad = expression == NpcExpression.SAD;
                    // No room above an eye at the top of the face: no brow, rather than one over the eye.
                    putAbove(out, inner, brow - (sad ? 2 : 1));
                    if (outer != inner) {
                        putAbove(out, outer, brow - (sad ? 1 : 2));
                    }
                }
                default -> {
                }
            }
        }
        return out;
    }

    /** Runs of neighbouring columns that have eye pixels: {first, last}. */
    private static List<int[]> eyes(int[] top) {
        List<int[]> eyes = new ArrayList<>();
        int start = -1;
        for (int x = 0; x <= 8; x++) {
            boolean here = x < 8 && top[x] >= 0;
            if (here && start < 0) {
                start = x;
            } else if (!here && start >= 0) {
                eyes.add(new int[] {start, x - 1});
                start = -1;
            }
        }
        return eyes;
    }

    private static void putAbove(int[] face, int x, int y) {
        if (y >= 0) {
            face[y * 8 + x] = LASH;
        }
    }

    private static void put(int[] face, int x, int y) {
        face[Math.clamp(y, 0, 7) * 8 + x] = LASH;
    }

    private static int[] readBlock(Picture part, int left, int top) {
        int[] block = new int[64];
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                block[y * 8 + x] = part.get(left + x, top + y);
            }
        }
        return block;
    }

    private static void writeBlock(Picture part, int left, int top, int[] block) {
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                part.set(left + x, top + y, block[y * 8 + x]);
            }
        }
    }
}
