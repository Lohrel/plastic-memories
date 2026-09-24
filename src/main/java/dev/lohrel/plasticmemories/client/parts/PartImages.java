package dev.lohrel.plasticmemories.client.parts;

import com.mojang.blaze3d.platform.NativeImage;
import dev.lohrel.plasticmemories.npc.PartPixels;
import dev.lohrel.plasticmemories.npc.SkinLayout;

/** Between a part's raw pixels (RGBA bytes, ADR 018) and the game's images (ABGR ints). */
public final class PartImages {
    private PartImages() {
    }

    public static NativeImage toImage(byte[] rgba) {
        NativeImage image = new NativeImage(SkinLayout.SIZE, SkinLayout.SIZE, true);
        for (int y = 0; y < SkinLayout.SIZE; y++) {
            for (int x = 0; x < SkinLayout.SIZE; x++) {
                int at = (y * SkinLayout.SIZE + x) * 4;
                image.setPixelRGBA(x, y, (rgba[at + 3] & 0xFF) << 24 | (rgba[at + 2] & 0xFF) << 16
                        | (rgba[at + 1] & 0xFF) << 8 | (rgba[at] & 0xFF));
            }
        }
        return image;
    }

    /** The part's pixels, or null if the image is not 64x64. */
    public static byte[] toRgba(NativeImage image) {
        if (image.getWidth() != SkinLayout.SIZE || image.getHeight() != SkinLayout.SIZE) {
            return null;
        }
        byte[] rgba = new byte[PartPixels.BYTES];
        for (int y = 0; y < SkinLayout.SIZE; y++) {
            for (int x = 0; x < SkinLayout.SIZE; x++) {
                int abgr = image.getPixelRGBA(x, y);
                int at = (y * SkinLayout.SIZE + x) * 4;
                rgba[at] = (byte) abgr;
                rgba[at + 1] = (byte) (abgr >> 8);
                rgba[at + 2] = (byte) (abgr >> 16);
                rgba[at + 3] = (byte) (abgr >>> 24);
            }
        }
        return PartPixels.canonical(rgba);
    }
}
