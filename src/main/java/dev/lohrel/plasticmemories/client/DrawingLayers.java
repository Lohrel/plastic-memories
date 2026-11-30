package dev.lohrel.plasticmemories.client;

import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.Occasion;
import dev.lohrel.plasticmemories.npc.Outfit;
import dev.lohrel.plasticmemories.npc.OutfitSlot;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;

/**
 * The layers a look shows while one of its places is being drawn (the part editor's preview). The place
 * holds a stand-in while the look is stacked, so the look treats it as worn: the drawing lands exactly
 * where the saved part will, a full outfit still hides top and bottom, and a bath outfit being drawn is
 * not taken for bare and covered by the towel.
 */
final class DrawingLayers {
    /** The layer the canvas fills: "<folder>/drawing". */
    static final String DRAWING = "drawing";
    /** A drawn-part id no saved drawing has, so the look keeps it like any drawn part. */
    private static final String STAND_IN = "c:" + "0".repeat(32);

    private DrawingLayers() {
    }

    /**
     * @param slot the outfit slot being drawn, or null for the body's skin or eyes
     * @param folder the drawn part's folder ("skin", "top", "clothes", ...)
     * @param withDrawing whether the drawing's own layer is listed, or left out
     */
    static List<String> of(NpcAppearance look, Occasion occasion, @Nullable OutfitSlot slot, String folder,
                           boolean withDrawing) {
        NpcAppearance held;
        if (slot == null) {
            held = folder.equals("skin") ? look.withSkin(STAND_IN) : look.withEyes(STAND_IN);
        } else {
            held = look.withOutfit(occasion, look.outfits().getOrDefault(occasion, Outfit.EMPTY).with(slot, STAND_IN));
        }
        List<String> layers = new ArrayList<>();
        boolean placed = false;
        for (String each : held.layers(occasion)) {
            if (each.endsWith("/" + STAND_IN)) {
                placed = true;
                if (withDrawing) {
                    layers.add(folder + "/" + DRAWING);
                }
            } else if (!each.endsWith("/")) {
                layers.add(each);
            }
        }
        if (withDrawing && !placed) {
            // A top or bottom under a full outfit is not worn: it goes just under the outfit, hidden as it will be.
            int full = 0;
            while (full < layers.size() && !layers.get(full).startsWith(OutfitSlot.FULL.folder + "/")) {
                full++;
            }
            layers.add(full, folder + "/" + DRAWING);
        }
        return layers;
    }
}
