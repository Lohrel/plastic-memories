package dev.lohrel.plasticmemories.client.entity;

import com.mojang.blaze3d.platform.NativeImage;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.client.parts.DrawnParts;
import dev.lohrel.plasticmemories.client.parts.PartImages;
import dev.lohrel.plasticmemories.npc.ChestArea;
import dev.lohrel.plasticmemories.npc.PartPixels;
import dev.lohrel.plasticmemories.npc.SkinLayout;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Stacks an NPC's parts into one skin texture (ADR 017): one texture and one draw, rather than a
 * layer per part fighting over the same pixels. Each distinct look is built once and kept; past a
 * handful, the look used longest ago is let go.
 */
public final class NpcSkins {
    private static final Logger LOGGER = LoggerFactory.getLogger(NpcSkins.class);
    /** Well past a busy village; each is a 64x64 texture, 16 KB. */
    private static final int KEPT = 128;
    private static final Map<List<String>, ResourceLocation> BUILT = new LinkedHashMap<>(16, 0.75f, true);
    /** Looks with a part that could not be read: not retried every frame, only after a resource reload. */
    private static final Set<List<String>> FAILED = new HashSet<>();
    /** Gives every texture its own name; a name is never reused while the game runs. */
    private static long built;
    /**
     * Textures let go of, released on the next client tick rather than at once: an NPC drawn earlier in
     * the same frame may still be waiting to use one.
     */
    private static final List<ResourceLocation> RETIRED = new java.util.ArrayList<>();

    private NpcSkins() {
    }


    /**
     * The texture for these layers, built on first use; empty if a part could not be read. Parts are
     * drawn for wide arms; for slim arms the arm areas are narrowed to the slim layout here, so one
     * file serves both and no sleeve colour spills onto a slim NPC's hands.
     */
    static Optional<ResourceLocation> textureFor(List<String> parts, boolean slimArms) {
        List<String> layers = slimArms ? append(parts, "#slim") : parts;
        ResourceLocation known = BUILT.get(layers);
        if (known != null) {
            return Optional.of(known);
        }
        if (FAILED.contains(layers)) {
            return Optional.empty();
        }
        // A drawn part not here yet is being fetched (DrawnParts): nothing is built or marked failed,
        // so the look is built as soon as it arrives. Until then the NPC wears a default skin.
        for (String layer : parts) {
            String part = layer.substring(layer.indexOf('/') + 1);
            if (PartPixels.isDrawnId(part) && DrawnParts.pixels(part).isEmpty()) {
                return Optional.empty();
            }
        }
        NativeImage stacked = new NativeImage(64, 64, true);
        try {
            for (String layer : parts) {
                try (NativeImage part = read(layer)) {
                    stack(stacked, part);
                }
            }
            if (slimArms) {
                for (int[] area : SkinLayout.armAreas()) {
                    narrowArm(stacked, area[0], area[1]);
                }
            }
        } catch (IOException failure) {
            stacked.close();
            FAILED.add(List.copyOf(layers));
            LOGGER.warn("Plastic Memories: could not read NPC part {}: {}", layers, failure.getMessage());
            return Optional.empty();
        }
        ResourceLocation location = ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID,
                "npc_skin/" + built++);
        Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(stacked));
        BUILT.put(List.copyOf(layers), location);
        forgetOldest();
        return Optional.of(location);
    }

    private static NativeImage read(String layer) throws IOException {
        String part = layer.substring(layer.indexOf('/') + 1);
        if (PartPixels.isDrawnId(part)) {
            return PartImages.toImage(DrawnParts.pixels(part).orElseThrow(() -> new IOException("not fetched yet")));
        }
        ResourceLocation file = ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID,
                "textures/npc/" + layer + ".png");
        try (InputStream stream = Minecraft.getInstance().getResourceManager().open(file)) {
            return NativeImage.read(stream);
        }
    }

    /**
     * Paints a part over what is there, respecting its transparency. Parts are all 64x64. A part that
     * leaves the chest area empty fills it from its own torso first (ChestArea).
     */
    private static void stack(NativeImage under, NativeImage over) {
        // Only a full-size part has a chest area; a resource pack's odd-sized image is stacked as is.
        if (over.getWidth() == 64 && over.getHeight() == 64) {
            ChestArea.fitIfEmpty(chestView(over));
        }
        for (int y = 0; y < Math.min(64, over.getHeight()); y++) {
            for (int x = 0; x < Math.min(64, over.getWidth()); x++) {
                int top = over.getPixelRGBA(x, y);
                int alpha = top >>> 24;
                if (alpha == 0) {
                    continue;
                }
                under.setPixelRGBA(x, y, alpha == 255 ? top : blend(under.getPixelRGBA(x, y), top, alpha));
            }
        }
    }

    /** Alpha-over for one pixel, in the ABGR order NativeImage stores. */
    private static int blend(int below, int above, int alpha) {
        int result = 0xff000000;
        for (int shift = 0; shift < 24; shift += 8) {
            int b = (below >>> shift) & 0xff;
            int a = (above >>> shift) & 0xff;
            result |= ((a * alpha + b * (255 - alpha)) / 255) << shift;
        }
        return result;
    }

    /**
     * Stacks layers ("skin/tan", "hair/c:...") into a new image for a screen to show, with any layer
     * named in {@code given} ("hair") taken from those pixels instead. A part that cannot be read yet is
     * left out rather than failing the picture. The caller closes the image.
     */
    public static NativeImage compose(List<String> layers, Map<String, byte[]> given, boolean slimArms) {
        NativeImage stacked = new NativeImage(64, 64, true);
        for (String layer : layers) {
            String kind = layer.substring(0, Math.max(0, layer.indexOf('/')));
            try (NativeImage part = given.containsKey(kind) ? PartImages.toImage(given.get(kind)) : read(layer)) {
                stack(stacked, part);
            } catch (IOException | RuntimeException notYet) {
                // Drawn without it.
            }
        }
        if (slimArms) {
            for (int[] area : SkinLayout.armAreas()) {
                narrowArm(stacked, area[0], area[1]);
            }
        }
        return stacked;
    }

    private static ChestArea.Pixels chestView(NativeImage image) {
        return new ChestArea.Pixels() {
            @Override
            public int get(int x, int y) {
                return image.getPixelRGBA(x, y);
            }

            @Override
            public void set(int x, int y, int value) {
                image.setPixelRGBA(x, y, value);
            }
        };
    }

    /** One part's pixels ("hair/bun_red", or a drawn part), to start a drawing from; null if unreadable. */
    public static byte[] pixelsOf(String layer) {
        try (NativeImage image = read(layer)) {
            return PartImages.toRgba(image);
        } catch (IOException | RuntimeException unreadable) {
            return null;
        }
    }

    private static List<String> append(List<String> list, String extra) {
        List<String> longer = new ArrayList<>(list);
        longer.add(extra);
        return longer;
    }

    /**
     * Re-lays one arm box from the wide layout (4 wide) to the slim one (3 wide): the front, back, top
     * and bottom each keep three of their four columns, dropping the one beside the box's "left" side
     * face, and move to where the slim model reads them. The sides, 4 deep either way, only move.
     */
    static void narrowArm(NativeImage image, int u, int v) {
        int[][] wide = new int[16][16];
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                wide[y][x] = image.getPixelRGBA(u + x, v + y);
                image.setPixelRGBA(u + x, v + y, 0);
            }
        }
        for (int[] move : SkinLayout.slimMoves()) {
            for (int y = move[3]; y < move[3] + move[4]; y++) {
                for (int x = 0; x < move[2]; x++) {
                    image.setPixelRGBA(u + move[1] + x, v + y, wide[y][move[0] + x]);
                }
            }
        }
    }

    /** After a resource reload: parts may have changed or appeared, so every look is built again. */
    static void forgetAll() {
        RETIRED.addAll(BUILT.values());
        BUILT.clear();
        FAILED.clear();
    }

    /** Between frames: frees the textures retired during the last one. */
    static void releaseRetired() {
        RETIRED.forEach(Minecraft.getInstance().getTextureManager()::release);
        RETIRED.clear();
    }

    private static void forgetOldest() {
        while (BUILT.size() > KEPT) {
            var oldest = BUILT.entrySet().iterator().next();
            RETIRED.add(oldest.getValue());
            BUILT.remove(oldest.getKey());
        }
    }
}
