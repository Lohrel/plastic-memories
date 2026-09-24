package dev.lohrel.plasticmemories.appearance;

/** Colours (0xAARRGGBB) to and from hue, saturation and value, and shading, for the part editor. */
public final class ColourMath {
    /** How far one lighten or darken moves a pixel toward white or black. */
    private static final float SHADE = 0.15f;

    private ColourMath() {
    }

    /** {hue 0-360, saturation 0-1, value 0-1, alpha 0-1}. */
    public static float[] toHsv(int argb) {
        float r = ((argb >> 16) & 0xFF) / 255f;
        float g = ((argb >> 8) & 0xFF) / 255f;
        float b = (argb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float delta = max - min;
        float hue;
        if (delta == 0) {
            hue = 0;
        } else if (max == r) {
            hue = 60 * (((g - b) / delta) % 6);
        } else if (max == g) {
            hue = 60 * ((b - r) / delta + 2);
        } else {
            hue = 60 * ((r - g) / delta + 4);
        }
        if (hue < 0) {
            hue += 360;
        }
        return new float[] {hue, max == 0 ? 0 : delta / max, max, (argb >>> 24) / 255f};
    }

    public static int fromHsv(float hue, float saturation, float value, float alpha) {
        float h = ((hue % 360) + 360) % 360;
        float s = Math.clamp(saturation, 0f, 1f);
        float v = Math.clamp(value, 0f, 1f);
        float chroma = v * s;
        float x = chroma * (1 - Math.abs((h / 60) % 2 - 1));
        float m = v - chroma;
        float r;
        float g;
        float b;
        switch ((int) (h / 60)) {
            case 0 -> { r = chroma; g = x; b = 0; }
            case 1 -> { r = x; g = chroma; b = 0; }
            case 2 -> { r = 0; g = chroma; b = x; }
            case 3 -> { r = 0; g = x; b = chroma; }
            case 4 -> { r = x; g = 0; b = chroma; }
            default -> { r = chroma; g = 0; b = x; }
        }
        return channel(Math.clamp(alpha, 0f, 1f)) << 24 | channel(r + m) << 16 | channel(g + m) << 8 | channel(b + m);
    }

    public static int lighten(int argb) {
        return toward(argb, 255);
    }

    public static int darken(int argb) {
        return toward(argb, 0);
    }

    private static int toward(int argb, int target) {
        int result = argb & 0xFF000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int c = (argb >> shift) & 0xFF;
            // At least one step, so channels near black or white do not round back to themselves.
            int step = Math.max(1, Math.round(Math.abs(target - c) * SHADE));
            int shaded = c == target ? c : c + Integer.signum(target - c) * Math.min(step, Math.abs(target - c));
            result |= shaded << shift;
        }
        return result;
    }

    private static int channel(float unit) {
        return Math.round(unit * 255);
    }
}
