package dev.lohrel.plasticmemories.client.parts;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.appearance.AppearancePresets;
import dev.lohrel.plasticmemories.appearance.ItemKind;
import dev.lohrel.plasticmemories.appearance.Wardrobe;
import dev.lohrel.plasticmemories.appearance.WardrobeItem;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.client.Minecraft;

/** This computer's wardrobe (ADR 032 §5), kept in step with the part files in the appearance folders. */
public final class ClientWardrobe {
    private static Wardrobe wardrobe;

    private ClientWardrobe() {
    }

    public static synchronized Wardrobe get() {
        if (wardrobe == null) {
            Path folder = Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve(PlasticMemories.MOD_ID)
                    .resolve("appearance");
            wardrobe = new Wardrobe(folder.resolve("wardrobe.json"), new AppearancePresets(folder.resolve("presets.json")));
        }
        return wardrobe;
    }

    /** Reads every appearance folder and brings the index in line with it; returns the items. */
    public static List<WardrobeItem> sync() {
        List<Wardrobe.Found> found = new ArrayList<>();
        Set<ItemKind> readInPart = EnumSet.noneOf(ItemKind.class);
        for (ItemKind kind : ItemKind.values()) {
            LocalParts.Listing listing = LocalParts.scan(kind.folder);
            if (!listing.complete()) {
                readInPart.add(kind);
            }
            for (LocalParts.LocalPart part : listing.parts()) {
                found.add(new Wardrobe.Found(kind, part.name(), part.id()));
            }
        }
        return get().sync(found, readInPart);
    }
}
