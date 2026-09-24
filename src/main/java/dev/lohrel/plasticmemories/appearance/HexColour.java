package dev.lohrel.plasticmemories.appearance;

import java.util.Locale;
import java.util.regex.Pattern;

/** Colours as typed in the part editor: #RRGGBB (opaque) or #AARRGGBB, to and from 0xAARRGGBB. */
public final class HexColour {
    private static final Pattern DIGITS = Pattern.compile("[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8}");

    private HexColour() {
    }

    /** The colour, or null if the text is not one. */
    public static Integer parse(String text) {
        String digits = text == null ? "" : text.strip();
        if (digits.startsWith("#")) {
            digits = digits.substring(1);
        }
        if (!DIGITS.matcher(digits).matches()) {
            return null;
        }
        long value = Long.parseLong(digits, 16);
        return (int) (digits.length() == 6 ? 0xFF000000L | value : value);
    }

    public static String format(int argb) {
        return (argb >>> 24) == 0xFF
                ? String.format(Locale.ROOT, "#%06X", argb & 0xFFFFFF)
                : String.format(Locale.ROOT, "#%08X", argb);
    }
}
