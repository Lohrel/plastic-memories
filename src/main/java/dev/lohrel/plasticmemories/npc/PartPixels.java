package dev.lohrel.plasticmemories.npc;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * A drawn part's pixels (ADR 018): 64x64, four bytes each (red, green, blue, alpha), rows top to
 * bottom. A part is named by its pixels, so the name alone says whether a copy is the right one.
 */
public final class PartPixels {
    public static final int BYTES = SkinLayout.SIZE * SkinLayout.SIZE * 4;
    public static final String PREFIX = "c:";
    /** 32 hex digits: 128 bits of SHA-256, far past any accidental or deliberate clash that matters here. */
    private static final int NAME_DIGITS = 32;
    private static final Pattern DRAWN = Pattern.compile("c:[0-9a-f]{" + NAME_DIGITS + "}");

    private PartPixels() {
    }

    /** A copy with fully transparent pixels zeroed: what looks the same is the same part. */
    public static byte[] canonical(byte[] rgba) {
        if (rgba == null || rgba.length != BYTES) {
            throw new IllegalArgumentException("A part is 64x64 RGBA: " + BYTES + " bytes.");
        }
        byte[] copy = rgba.clone();
        for (int at = 0; at < BYTES; at += 4) {
            if (copy[at + 3] == 0) {
                copy[at] = 0;
                copy[at + 1] = 0;
                copy[at + 2] = 0;
            }
        }
        return copy;
    }

    public static String idOf(byte[] rgba) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical(rgba));
            return PREFIX + HexFormat.of().formatHex(digest).substring(0, NAME_DIGITS);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is part of every Java runtime", impossible);
        }
    }

    public static boolean isDrawnId(String name) {
        return name != null && DRAWN.matcher(name).matches();
    }
}
