package dev.lohrel.plasticmemories.client.parts;

import com.mojang.blaze3d.platform.NativeImage;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.appearance.SkinImport;
import dev.lohrel.plasticmemories.npc.SkinLayout;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;

/**
 * Reading skins to import (ADR 020): PNG files dropped on the import screen or kept in the import
 * folder. Only 64x64 and old 64x32 skins are read, checked from the file's header before decoding.
 */
public final class SkinFiles {
    private static final long MAX_FILE_BYTES = 262_144;
    private static final long PNG_SIGNATURE = 0x89504E470D0A1A0AL;
    private static final int IHDR = 0x49484452;
    /** More than anyone keeps to import; stops a huge folder from stalling the screen. */
    private static final int MAX_LISTED = 200;

    /**
     * A skin read into the 64x64 layout (ARGB), arms as drawn, and whether they look slim. Slim arms
     * are widened only when sorting starts (see forArms), so a wrong guess can be switched.
     */
    public record Skin(String name, int[] pixels, boolean slim) {
    }

    /** The skin in our wide layout, its arms widened first if they are drawn slim. */
    public static int[] forArms(int[] pixels, boolean slim) {
        int[] wide = pixels.clone();
        if (slim) {
            SkinLayout.widenArms(SkinImport.picture(wide));
        }
        return wide;
    }

    private SkinFiles() {
    }

    public static Path folder() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(PlasticMemories.MOD_ID)
                .resolve("appearance").resolve("import");
    }

    /** The PNG files in the import folder, by name. */
    public static List<Path> listed() {
        List<Path> files = new ArrayList<>();
        try {
            Files.createDirectories(folder());
            try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder())) {
                for (Path file : stream) {
                    // Any case: "Skin.PNG" is a skin too.
                    if (file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png")) {
                        files.add(file);
                    }
                }
            }
        } catch (IOException unreadable) {
            return files;
        }
        files.sort(Comparator.comparing(file -> file.getFileName().toString().toLowerCase(Locale.ROOT)));
        return files.size() > MAX_LISTED ? List.copyOf(files.subList(0, MAX_LISTED)) : files;
    }

    /** The skin in the file, or null if it is not a 64x64 or 64x32 PNG. */
    public static Skin read(Path file) {
        try {
            if (!file.toString().toLowerCase(Locale.ROOT).endsWith(".png") || Files.size(file) > MAX_FILE_BYTES) {
                return null;
            }
            int height = pngHeight(file);
            if (height != 64 && height != 32) {
                return null;
            }
            int[] pixels;
            // Read as RGBA whatever the file stores (RGB, a palette): the pixels are read as RGBA below.
            try (InputStream stream = Files.newInputStream(file);
                 NativeImage image = NativeImage.read(NativeImage.Format.RGBA, stream)) {
                pixels = new int[SkinLayout.SIZE * height];
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < SkinLayout.SIZE; x++) {
                        int abgr = image.getPixelRGBA(x, y);
                        pixels[y * SkinLayout.SIZE + x] = (abgr & 0xFF00FF00) | (abgr & 0xFF) << 16 | (abgr >> 16) & 0xFF;
                    }
                }
            }
            boolean legacy = height == 32;
            if (legacy) {
                pixels = SkinImport.upgradeLegacy(pixels);
            }
            SkinImport.solidBody(pixels);
            // Old skins predate slim arms: always wide.
            boolean slim = !legacy && SkinImport.slim(pixels);
            String name = file.getFileName().toString();
            return new Skin(name.substring(0, name.length() - ".png".length()), pixels, slim);
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }

    /** The height from the PNG header if it is 64 wide; -1 otherwise. A small file can claim a huge image. */
    private static int pngHeight(Path file) throws IOException {
        byte[] header = new byte[24];
        try (InputStream stream = Files.newInputStream(file)) {
            if (stream.readNBytes(header, 0, header.length) < header.length) {
                return -1;
            }
        }
        ByteBuffer bytes = ByteBuffer.wrap(header);
        return bytes.getLong(0) == PNG_SIGNATURE && bytes.getInt(12) == IHDR && bytes.getInt(16) == SkinLayout.SIZE
                ? bytes.getInt(20) : -1;
    }
}
