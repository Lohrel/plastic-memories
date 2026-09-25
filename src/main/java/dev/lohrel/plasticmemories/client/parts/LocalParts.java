package dev.lohrel.plasticmemories.client.parts;

import com.mojang.blaze3d.platform.NativeImage;
import dev.lohrel.plasticmemories.PlasticMemories;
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
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The player's own parts (ADR 018): PNG files in config/plastic_memories/appearance/<layer>/, drawn in
 * the game or dropped in by hand. A file that is not a 64x64 image is left alone and not offered.
 */
public final class LocalParts {
    private static final Logger LOGGER = LoggerFactory.getLogger(LocalParts.class);
    public static final List<String> LAYERS = List.of("skin", "eyes", "hair", "clothes");
    /** Plenty for anyone's wardrobe; keeps a folder of thousands from stalling the editor. */
    private static final int MAX_PER_LAYER = 200;
    private static final long MAX_FILE_BYTES = 262_144;
    public static final int MAX_NAME = 32;
    private static final long PNG_SIGNATURE = 0x89504E470D0A1A0AL;
    private static final int IHDR = 0x49484452;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9 _-]{1," + MAX_NAME + "}");

    /** @param id the part's name in a look, from its pixels */
    public record LocalPart(String name, String id, byte[] pixels) {
    }

    private LocalParts() {
    }

    public static Path folder(String layer) {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(PlasticMemories.MOD_ID)
                .resolve("appearance").resolve(layer);
    }

    /** Every usable part in the layer's folder, by name; each is also made known to DrawnParts. */
    public static List<LocalPart> list(String layer) {
        requireLayer(layer);
        Path folder = folder(layer);
        List<LocalPart> parts = new ArrayList<>();
        if (!Files.isDirectory(folder)) {
            return parts;
        }
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, "*.png")) {
            for (Path file : files) {
                if (parts.size() >= MAX_PER_LAYER) {
                    break;
                }
                byte[] pixels = read(file);
                if (pixels != null) {
                    String name = file.getFileName().toString();
                    name = name.substring(0, name.length() - ".png".length());
                    parts.add(new LocalPart(name, DrawnParts.remember(pixels), pixels));
                }
            }
        } catch (IOException failure) {
            LOGGER.warn("Plastic Memories: could not list {}: {}", folder, failure.getMessage());
        }
        parts.sort(Comparator.comparing(part -> part.name().toLowerCase(Locale.ROOT)));
        return parts;
    }

    /** Saves a drawing under a name (replacing one of the same name); returns the part's name in a look. */
    public static String save(String layer, String name, byte[] rgba) throws IOException {
        requireLayer(layer);
        if (!validName(name)) {
            throw new IllegalArgumentException("A part name is 1 to " + MAX_NAME + " letters, digits, spaces, - or _.");
        }
        Files.createDirectories(folder(layer));
        try (NativeImage image = PartImages.toImage(rgba)) {
            image.writeToFile(folder(layer).resolve(name.strip() + ".png"));
        }
        return DrawnParts.remember(rgba);
    }

    /**
     * Removes the part's file, by its exact name ("hat " is not "hat"); looks and presets wearing it
     * keep it, since they name it by its pixels.
     */
    public static void delete(String layer, String name) throws IOException {
        requireLayer(layer);
        PartFiles.delete(folder(layer), name);
    }

    /** Gives a part a new name; refused if another part has that name. */
    public static void rename(String layer, String from, String to) throws IOException {
        requireLayer(layer);
        PartFiles.rename(folder(layer), from, to);
    }

    /** A name exactly as save() writes it: valid, and nothing to strip. */
    public static boolean savedName(String name) {
        return validName(name) && name.equals(name.strip());
    }

    public static boolean validName(String name) {
        return name != null && NAME.matcher(name.strip()).matches();
    }

    private static byte[] read(Path file) {
        try {
            if (Files.size(file) > MAX_FILE_BYTES || !isSmallPng(file)) {
                return null;
            }
            try (InputStream stream = Files.newInputStream(file); NativeImage image = NativeImage.read(stream)) {
                return PartImages.toRgba(image);
            }
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }

    /**
     * Reads only the PNG header: a small file can claim an enormous image, which decoding would try to
     * allocate. Anything but a 64x64 PNG is refused before it is decoded.
     */
    private static boolean isSmallPng(Path file) throws IOException {
        byte[] header = new byte[24];
        try (InputStream stream = Files.newInputStream(file)) {
            if (stream.readNBytes(header, 0, header.length) < header.length) {
                return false;
            }
        }
        ByteBuffer bytes = ByteBuffer.wrap(header);
        return bytes.getLong(0) == PNG_SIGNATURE && bytes.getInt(12) == IHDR
                && bytes.getInt(16) == SkinLayout.SIZE && bytes.getInt(20) == SkinLayout.SIZE;
    }

    private static void requireLayer(String layer) {
        if (!LAYERS.contains(layer)) {
            throw new IllegalArgumentException("Unknown layer: " + layer);
        }
    }
}
