package dev.lohrel.plasticmemories.npc;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The 64x64 player-skin layout (wide arms), face by face: which body area a pixel belongs to, its
 * mirror image on the other side of the body, and which pixels slim arms never show (ADR 018).
 */
public final class SkinLayout {
    public static final int SIZE = 64;

    /** One box of the model and its texture area: (u, v) its corner, w/h/d its size in pixels. */
    public enum Box {
        HEAD("Head", 0, 0, 8, 8, 8),
        HAT("Hat layer", 32, 0, 8, 8, 8),
        TORSO("Torso", 16, 16, 8, 12, 4),
        JACKET("Jacket layer", 16, 32, 8, 12, 4),
        RIGHT_ARM("Right arm", 40, 16, 4, 12, 4),
        RIGHT_SLEEVE("Right sleeve", 40, 32, 4, 12, 4),
        LEFT_ARM("Left arm", 32, 48, 4, 12, 4),
        LEFT_SLEEVE("Left sleeve", 48, 48, 4, 12, 4),
        RIGHT_LEG("Right leg", 0, 16, 4, 12, 4),
        RIGHT_TROUSER("Right trouser", 0, 32, 4, 12, 4),
        LEFT_LEG("Left leg", 16, 48, 4, 12, 4),
        LEFT_TROUSER("Left trouser", 0, 48, 4, 12, 4),
        // The chest's own area (ChestArea): flat 8x8 blocks, front only, in the layout's unused strip.
        CHEST_RIGHT("Chest right", ChestArea.LEFT, ChestArea.TOP, 8, 8, 0),
        CHEST_LEFT("Chest left", ChestArea.LEFT, ChestArea.TOP + 8, 8, 8, 0),
        CHEST_LAYER_RIGHT("Chest layer right", ChestArea.LEFT, ChestArea.TOP + 16, 8, 8, 0),
        CHEST_LAYER_LEFT("Chest layer left", ChestArea.LEFT, ChestArea.TOP + 24, 8, 8, 0),
        // Expression faces (FaceArea): flat 8x8 blocks, front only, in the unused top row.
        FACE_CLOSED("Face (closed)", 0, 0, 8, 8, 0),
        FACE_HAPPY("Face (happy)", 24, 0, 8, 8, 0),
        FACE_SAD("Face (sad)", 32, 0, 8, 8, 0),
        FACE_ANGRY("Face (angry)", 56, 0, 8, 8, 0);

        public final String label;
        final int u;
        final int v;
        final int w;
        final int h;
        final int d;

        Box(String label, int u, int v, int w, int h, int d) {
            this.label = label;
            this.u = u;
            this.v = v;
            this.w = w;
            this.h = h;
            this.d = d;
        }

        /** The same box on the other side of the body; the head and torso are their own. */
        Box partner() {
            return switch (this) {
                case RIGHT_ARM -> LEFT_ARM;
                case LEFT_ARM -> RIGHT_ARM;
                case RIGHT_SLEEVE -> LEFT_SLEEVE;
                case LEFT_SLEEVE -> RIGHT_SLEEVE;
                case RIGHT_LEG -> LEFT_LEG;
                case LEFT_LEG -> RIGHT_LEG;
                case RIGHT_TROUSER -> LEFT_TROUSER;
                case LEFT_TROUSER -> RIGHT_TROUSER;
                case CHEST_RIGHT -> CHEST_LEFT;
                case CHEST_LEFT -> CHEST_RIGHT;
                case CHEST_LAYER_RIGHT -> CHEST_LAYER_LEFT;
                case CHEST_LAYER_LEFT -> CHEST_LAYER_RIGHT;
                default -> this;
            };
        }

        /** A flat block with only a front: one of our own areas (chest, expressions), not a box of the model. */
        public boolean flat() {
            return d == 0;
        }

        boolean isArm() {
            return this == RIGHT_ARM || this == RIGHT_SLEEVE || this == LEFT_ARM || this == LEFT_SLEEVE;
        }

        Face face(Side side) {
            return switch (side) {
                case TOP -> new Face(this, side, u + d, v, w, d);
                case BOTTOM -> new Face(this, side, u + d + w, v, w, d);
                case RIGHT -> new Face(this, side, u, v + d, d, h);
                case FRONT -> new Face(this, side, u + d, v + d, w, h);
                case LEFT -> new Face(this, side, u + d + w, v + d, d, h);
                case BACK -> new Face(this, side, u + d + w + d, v + d, w, h);
            };
        }
    }

    public enum Side {
        TOP("top"), BOTTOM("bottom"), RIGHT("right side"), FRONT("front"), LEFT("left side"), BACK("back");

        final String label;

        Side(String label) {
            this.label = label;
        }

        /** Mirroring swaps the two sides and keeps the rest. */
        Side mirrored() {
            return this == RIGHT ? LEFT : this == LEFT ? RIGHT : this;
        }
    }

    /** One face's rectangle on the texture. */
    public record Face(Box box, Side side, int x, int y, int width, int height) {
        public boolean contains(int px, int py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }

        public String label() {
            return box.label + ", " + side.label;
        }
    }

    /**
     * How the game narrows an arm box to the slim layout (narrowArms), relative to the box's
     * corner: {from column, to column, width, first row, rows} for the top, bottom, then the four sides.
     * Each 4-wide face keeps three columns; the 4-deep sides only move.
     */
    private static final int[][] SLIM_MOVES = {{4, 4, 3, 0, 4}, {8, 7, 3, 0, 4}, {0, 0, 4, 4, 12}, {4, 4, 3, 4, 12},
            {8, 7, 4, 4, 12}, {13, 11, 3, 4, 12}};

    /** The corners of the four arm boxes (arm and sleeve, each side), each a 16x16 area. */
    private static final int[][] ARM_AREAS = {{40, 16}, {40, 32}, {32, 48}, {48, 48}};

    /** A copy of SLIM_MOVES. */
    public static int[][] slimMoves() {
        return deepCopy(SLIM_MOVES);
    }

    /** A copy of ARM_AREAS. */
    public static int[][] armAreas() {
        return deepCopy(ARM_AREAS);
    }

    /** Re-lays every arm from the wide layout to the slim one (see SLIM_MOVES). */
    public static void narrowArms(Picture picture) {
        for (int[] area : ARM_AREAS) {
            int[][] wide = readArea(picture, area);
            for (int[] move : SLIM_MOVES) {
                for (int y = move[3]; y < move[3] + move[4]; y++) {
                    for (int x = 0; x < move[2]; x++) {
                        picture.set(area[0] + move[1] + x, area[1] + y, wide[y][move[0] + x]);
                    }
                }
            }
        }
    }

    /**
     * Re-lays every arm from the slim layout to the wide one, the reverse of {@link #narrowArms}: each
     * face narrowed there gets back its dropped column as a copy of its neighbour.
     */
    public static void widenArms(Picture picture) {
        for (int[] area : ARM_AREAS) {
            int[][] slim = readArea(picture, area);
            for (int[] move : SLIM_MOVES) {
                for (int y = move[3]; y < move[3] + move[4]; y++) {
                    for (int x = 0; x < move[2]; x++) {
                        picture.set(area[0] + move[0] + x, area[1] + y, slim[y][move[1] + x]);
                    }
                    if (move[2] == 3) {
                        // Faces starting on a multiple of four lost their last column; the back its first.
                        boolean lostLast = move[0] % 4 == 0;
                        int dropped = lostLast ? move[0] + 3 : move[0] - 1;
                        int neighbour = lostLast ? move[0] + 2 : move[0];
                        picture.set(area[0] + dropped, area[1] + y, picture.get(area[0] + neighbour, area[1] + y));
                    }
                }
            }
        }
    }

    /** An arm's 16x16 area, cleared after reading so a re-lay leaves nothing stale behind. */
    private static int[][] readArea(Picture picture, int[] area) {
        int[][] pixels = new int[16][16];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                pixels[y][x] = picture.get(area[0] + x, area[1] + y);
                picture.set(area[0] + x, area[1] + y, 0);
            }
        }
        return pixels;
    }

    private static int[][] deepCopy(int[][] table) {
        int[][] copy = new int[table.length][];
        for (int i = 0; i < table.length; i++) {
            copy[i] = table[i].clone();
        }
        return copy;
    }

    public static final List<Face> FACES;

    static {
        List<Face> faces = new ArrayList<>();
        for (Box box : Box.values()) {
            for (Side side : box.flat() ? new Side[] {Side.FRONT} : Side.values()) {
                faces.add(box.face(side));
            }
        }
        FACES = List.copyOf(faces);
    }

    private SkinLayout() {
    }

    public static Optional<Face> faceAt(int x, int y) {
        for (Face face : FACES) {
            if (face.contains(x, y)) {
                return Optional.of(face);
            }
        }
        return Optional.empty();
    }

    /**
     * The pixel on the other side of the body that mirrors this one, as {x, y}; null outside every face.
     * The front, back, top and bottom flip within the partner's same face; a side becomes the partner's
     * opposite side, read from the other edge.
     */
    public static int[] mirror(int x, int y) {
        Face face = faceAt(x, y).orElse(null);
        if (face == null) {
            return null;
        }
        Face target = face.box().partner().face(face.side().mirrored());
        int dx = x - face.x();
        int dy = y - face.y();
        return new int[] {target.x() + (face.width() - 1 - dx), target.y() + dy};
    }

    /**
     * Whether a slim-armed NPC never shows this pixel: each arm face narrower than its wide self loses
     * one column when the game narrows the arms (the column next to the box's left side, see narrowArms).
     */
    public static boolean unusedWhenSlim(int x, int y) {
        Face face = faceAt(x, y).orElse(null);
        if (face == null || !face.box().isArm()) {
            return false;
        }
        int column = x - face.x();
        return switch (face.side()) {
            case TOP, BOTTOM, FRONT -> column == face.width() - 1;
            case BACK -> column == 0;
            default -> false;
        };
    }
}
