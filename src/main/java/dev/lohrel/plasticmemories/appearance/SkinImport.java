package dev.lohrel.plasticmemories.appearance;

import dev.lohrel.plasticmemories.npc.PartPixels;
import dev.lohrel.plasticmemories.npc.Picture;
import dev.lohrel.plasticmemories.npc.SkinLayout;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Turning a normal skin into our layers (ADR 020, ADR 032 §10): reading old and slim skins into our wide
 * 64x64 layout, finding the skin tone, and a first guess at which layer each pixel belongs to, its clothes
 * split by place into top, bottom and shoes. The player corrects the guess (LayerSorting). Colours are
 * 0xAARRGGBB, row by row.
 */
public final class SkinImport {
    /** Our layers, in the order they are stacked, each with the folder its parts go in. */
    public enum Layer {
        SKIN("skin"), EYES("eyes"), BOTTOM("bottom"), SHOES("shoes"), TOP("top"), HAIR("hair");

        public final String folder;

        Layer(String folder) {
            this.folder = folder;
        }
    }

    private static final int SIZE = SkinLayout.SIZE;
    private static final Pattern IMPORT_NAME = Pattern.compile("[A-Za-z0-9 _-]{1,24}");
    /** How far (in RGB, squared) a colour may be from the skin tone and still count as skin: shading, mostly. */
    private static final int CLOSE_TO_TONE = 60 * 60;
    /** When a skin has no clear tone at all: a plain light skin colour. */
    private static final int FALLBACK_TONE = 0xFFE0B090;
    /** Face rows (from the top of the head's front) that hold the eyes, and those that hold the mouth. */
    private static final int EYE_ROWS_FROM = 3;
    private static final int EYE_ROWS_TO = 5;
    private static final int MOUTH_ROWS_FROM = 6;

    private SkinImport() {
    }

    /** The inner boxes: the body itself, which the skin layer must cover without holes. */
    public static boolean inner(SkinLayout.Box box) {
        return switch (box) {
            case HEAD, TORSO, RIGHT_ARM, LEFT_ARM, RIGHT_LEG, LEFT_LEG -> true;
            default -> false;
        };
    }

    /** Whether a box is an outer layer: the hat is hair, the rest clothes (see {@link #clothesAt}). */
    private static boolean outer(SkinLayout.Box box) {
        return switch (box) {
            case HAT, JACKET, RIGHT_SLEEVE, LEFT_SLEEVE, RIGHT_TROUSER, LEFT_TROUSER -> true;
            default -> false;
        };
    }

    /** Clothes by where they are: the torso and arms a top, the feet shoes, the rest of the legs a bottom. */
    private static Layer clothesAt(int x, int y) {
        if (SlotArea.allows(ItemKind.TOP, x, y)) {
            return Layer.TOP;
        }
        return SlotArea.allows(ItemKind.SHOES, x, y) ? Layer.SHOES : Layer.BOTTOM;
    }

    /** Below this brightness (0-255) a pixel of a built-in skin's body is underclothes, not skin. */
    private static final int UNDERCLOTHES_BRIGHTNESS = 128;

    /**
     * The underclothes of a built-in skin (ADR 017), to wear under a downloaded skin's clothes: its dark
     * pixels on the body below the head (the built-in skins are light-skinned with dark underclothes).
     */
    public static int[] underclothes(int[] builtIn) {
        int[] template = new int[SIZE * SIZE];
        for (SkinLayout.Face face : SkinLayout.FACES) {
            if (!inner(face.box()) || face.box() == SkinLayout.Box.HEAD) {
                continue;
            }
            for (int y = face.y(); y < face.y() + face.height(); y++) {
                for (int x = face.x(); x < face.x() + face.width(); x++) {
                    int colour = builtIn[y * SIZE + x];
                    int brightness = (((colour >> 16) & 0xFF) * 3 + ((colour >> 8) & 0xFF) * 6 + (colour & 0xFF)) / 10;
                    if ((colour >>> 24) != 0 && brightness < UNDERCLOTHES_BRIGHTNESS) {
                        template[y * SIZE + x] = colour;
                    }
                }
            }
        }
        return template;
    }

    public static Picture picture(int[] pixels) {
        return new Picture() {
            @Override
            public int get(int x, int y) {
                return pixels[y * SIZE + x];
            }

            @Override
            public void set(int x, int y, int argb) {
                pixels[y * SIZE + x] = argb;
            }
        };
    }

    /**
     * A 64x32 skin in the 64x64 layout, as the game reads one: the left leg and arm are the right ones
     * mirrored, face by face.
     */
    public static int[] upgradeLegacy(int[] old) {
        int[] skin = new int[SIZE * SIZE];
        System.arraycopy(old, 0, skin, 0, SIZE * 32);
        int[][] copies = {
                {4, 16, 16, 32, 4, 4}, {8, 16, 16, 32, 4, 4}, {0, 20, 24, 32, 4, 12}, {4, 20, 16, 32, 4, 12},
                {8, 20, 8, 32, 4, 12}, {12, 20, 16, 32, 4, 12}, {44, 16, -8, 32, 4, 4}, {48, 16, -8, 32, 4, 4},
                {40, 20, 0, 32, 4, 12}, {44, 20, -8, 32, 4, 12}, {48, 20, -16, 32, 4, 12}, {52, 20, -8, 32, 4, 12}};
        for (int[] c : copies) {
            for (int y = 0; y < c[5]; y++) {
                for (int x = 0; x < c[4]; x++) {
                    int from = (c[1] + y) * SIZE + c[0] + x;
                    int to = (c[1] + c[3] + y) * SIZE + c[0] + c[2] + (c[4] - 1 - x);
                    skin[to] = old[from];
                }
            }
        }
        // As the game does: an old hat area with no clear pixel at all was a solid background.
        boolean anyClear = false;
        for (int y = 0; y < 32 && !anyClear; y++) {
            for (int x = 32; x < 64; x++) {
                anyClear |= (skin[y * SIZE + x] >>> 24) < 128;
            }
        }
        if (!anyClear) {
            for (int y = 0; y < 32; y++) {
                for (int x = 32; x < 64; x++) {
                    skin[y * SIZE + x] = 0;
                }
            }
        }
        return skin;
    }

    /**
     * Makes half-clear pixels of the body solid, as the game draws them; fully clear ones stay clear,
     * so the skin layer fills them with the skin tone instead of black.
     */
    public static void solidBody(int[] skin) {
        int[][] areas = {{0, 0, 32, 16}, {0, 16, 64, 32}, {16, 48, 48, 64}};
        for (int[] area : areas) {
            for (int y = area[1]; y < area[3]; y++) {
                for (int x = area[0]; x < area[2]; x++) {
                    int colour = skin[y * SIZE + x];
                    if ((colour >>> 24) != 0) {
                        skin[y * SIZE + x] = colour | 0xFF000000;
                    }
                }
            }
        }
    }

    /**
     * A name for an import: 1 to 24 letters, digits, spaces, - or _, so each part's name ("Mia clothes")
     * fits and nothing is ever saved under a bare layer name.
     */
    public static boolean validName(String name) {
        return name != null && IMPORT_NAME.matcher(name).matches() && !name.isBlank()
                && name.strip().equals(name);
    }

    /**
     * A slim skin leaves the right arm's last two back columns (x 54-55, y 20-31) empty. An arm with
     * nothing on its front either is not slim, just empty.
     */
    public static boolean slim(int[] skin) {
        boolean drawn = false;
        for (int y = 20; y < 32; y++) {
            for (int x = 44; x < 47; x++) {
                drawn |= (skin[y * SIZE + x] >>> 24) != 0;
            }
        }
        if (!drawn) {
            return false;
        }
        for (int y = 20; y < 32; y++) {
            if ((skin[y * SIZE + 54] >>> 24) != 0 || (skin[y * SIZE + 55] >>> 24) != 0) {
                return false;
            }
        }
        return true;
    }

    /** The most common colour in the middle of the face and on the hands. */
    public static int skinTone(int[] skin) {
        Map<Integer, Integer> counts = new HashMap<>();
        // The face counts double: gloves or boots of one colour must not outvote it.
        count(skin, counts, 9, 9, 14, 15);
        count(skin, counts, 9, 9, 14, 15);
        count(skin, counts, 44, 30, 47, 31);
        count(skin, counts, 36, 62, 39, 63);
        return counts.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey)
                .orElse(FALLBACK_TONE);
    }

    private static void count(int[] skin, Map<Integer, Integer> counts, int x0, int y0, int x1, int y1) {
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                int colour = skin[y * SIZE + x];
                if ((colour >>> 24) != 0) {
                    counts.merge(colour, 1, Integer::sum);
                }
            }
        }
    }

    /** A layer's colours as a part's bytes (PartPixels). */
    public static byte[] toRgba(int[] argb) {
        byte[] rgba = new byte[PartPixels.BYTES];
        for (int i = 0; i < argb.length; i++) {
            rgba[i * 4] = (byte) (argb[i] >> 16);
            rgba[i * 4 + 1] = (byte) (argb[i] >> 8);
            rgba[i * 4 + 2] = (byte) argb[i];
            rgba[i * 4 + 3] = (byte) (argb[i] >>> 24);
        }
        return PartPixels.canonical(rgba);
    }

    public static boolean empty(int[] argb) {
        for (int colour : argb) {
            if ((colour >>> 24) != 0) {
                return false;
            }
        }
        return true;
    }

    public static boolean closeToTone(int colour, int tone) {
        int dr = ((colour >> 16) & 0xFF) - ((tone >> 16) & 0xFF);
        int dg = ((colour >> 8) & 0xFF) - ((tone >> 8) & 0xFF);
        int db = (colour & 0xFF) - (tone & 0xFF);
        return dr * dr + dg * dg + db * db < CLOSE_TO_TONE;
    }

    /**
     * The first guess at each pixel's layer, by place and colour; null where the skin is clear or
     * outside the model. On the face, other than skin: the eye rows are eyes, the rows above are hair,
     * the mouth rows stay skin. Elsewhere on the head, hair; on the body, clothes.
     */
    public static Layer[] firstSplit(int[] skin, int tone) {
        Layer[] owners = new Layer[SIZE * SIZE];
        for (SkinLayout.Face face : SkinLayout.FACES) {
            SkinLayout.Box box = face.box();
            if (!inner(box) && !outer(box)) {
                continue;
            }
            for (int y = face.y(); y < face.y() + face.height(); y++) {
                for (int x = face.x(); x < face.x() + face.width(); x++) {
                    int colour = skin[y * SIZE + x];
                    if ((colour >>> 24) == 0) {
                        continue;
                    }
                    owners[y * SIZE + x] = box == SkinLayout.Box.HAT ? Layer.HAIR
                            : outer(box) ? clothesAt(x, y) : innerGuess(face, x, y, colour, tone);
                }
            }
        }
        return owners;
    }

    private static Layer innerGuess(SkinLayout.Face face, int x, int y, int colour, int tone) {
        int row = y - face.y();
        if (closeToTone(colour, tone)) {
            return Layer.SKIN;
        }
        if (face.box() != SkinLayout.Box.HEAD) {
            return clothesAt(x, y);
        }
        if (face.side() != SkinLayout.Side.FRONT) {
            return Layer.HAIR;
        }
        if (row >= MOUTH_ROWS_FROM) {
            return Layer.SKIN;
        }
        return row >= EYE_ROWS_FROM && row <= EYE_ROWS_TO ? Layer.EYES : Layer.HAIR;
    }
}
