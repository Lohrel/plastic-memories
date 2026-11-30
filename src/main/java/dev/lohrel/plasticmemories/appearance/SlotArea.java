package dev.lohrel.plasticmemories.appearance;

import dev.lohrel.plasticmemories.npc.SkinLayout;
import dev.lohrel.plasticmemories.npc.SkinLayout.Box;
import dev.lohrel.plasticmemories.npc.SkinLayout.Side;
import java.util.EnumSet;
import java.util.Set;

/**
 * Where each kind of item draws on the skin layout (ADR 032 §9), so a top and a bottom from different
 * drawings always fit together: a top on the torso and arms, a bottom on the legs down to the shoes, the
 * shoes on the lowest four rows of the legs and their soles, hair on the head and down her back. The body
 * and accessories go anywhere.
 */
public final class SlotArea {
    /** The rows of a leg's sides that are the shoes', counted up from the foot. */
    static final int SHOE_ROWS = 4;

    private static final Set<Box> HEAD = EnumSet.of(Box.HEAD, Box.HAT, Box.FACE_CLOSED, Box.FACE_HAPPY,
            Box.FACE_SAD, Box.FACE_ANGRY);
    private static final Set<Box> UPPER = EnumSet.of(Box.TORSO, Box.JACKET, Box.RIGHT_ARM, Box.RIGHT_SLEEVE,
            Box.LEFT_ARM, Box.LEFT_SLEEVE, Box.CHEST_RIGHT, Box.CHEST_LEFT, Box.CHEST_LAYER_RIGHT, Box.CHEST_LAYER_LEFT);
    private static final Set<Box> LEGS = EnumSet.of(Box.RIGHT_LEG, Box.RIGHT_TROUSER, Box.LEFT_LEG, Box.LEFT_TROUSER);

    private SlotArea() {
    }

    public static boolean allows(ItemKind kind, int x, int y) {
        SkinLayout.Face face = SkinLayout.faceAt(x, y).orElse(null);
        if (face == null) {
            return false;
        }
        Box box = face.box();
        boolean shoes = LEGS.contains(box) && (face.side() == Side.BOTTOM
                || face.side() != Side.TOP && y >= face.y() + face.height() - SHOE_ROWS);
        boolean bottom = LEGS.contains(box) && !shoes;
        return switch (kind) {
            case HAIR -> HEAD.contains(box)
                    || (box == Box.TORSO || box == Box.JACKET) && face.side() == Side.BACK;
            case HAT -> HEAD.contains(box);
            case TOP -> UPPER.contains(box);
            case BOTTOM -> bottom;
            case SHOES -> shoes;
            case FULL -> UPPER.contains(box) || bottom;
            case SKIN, EYES, ACCESSORY -> true;
        };
    }
}
