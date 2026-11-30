package dev.lohrel.plasticmemories.npc;

import java.util.List;
import java.util.stream.Stream;

/**
 * The built-in parts an NPC can be dressed in (ADR 017), by layer. Each is a 64x64 PNG in the player
 * skin layout under assets/plastic_memories/textures/npc/<layer>/<id>.png. Kept here, in code both
 * sides share, so the server can check a part exists without the client's resource manager.
 */
public final class AppearanceParts {
    public static final List<String> SKINS = List.of("light", "tan", "medium", "dark");
    public static final List<String> EYES = List.of("brown", "blue", "green", "grey");
    public static final List<String> HAIR = List.of("short_brown", "long_black", "bun_red", "bob_blonde");
    public static final List<String> CLOTHES = List.of("tunic", "dress", "overalls", "robe");
    /** Worn instead of the clothes while bathing, unless her Bathwear says otherwise. */
    public static final String TOWEL = "towel";
    /** What a Full outfit slot can hold of this build's own (ADR 032): the clothes, and the towel. */
    public static final List<String> FULL_OUTFITS = List.of("tunic", "dress", "overalls", "robe", TOWEL);

    private AppearanceParts() {
    }

    /**
     * The part if this build ships it or it is a drawn part's name (ADR 018), or empty: an unknown name
     * is dropped, never guessed at. Whether the server has a drawn part is checked where a look arrives.
     */
    static String known(List<String> layer, String part) {
        return part != null && (layer.contains(part) || PartPixels.isDrawnId(part)) ? part : "";
    }

    /** Every drawn part a look uses: its body's, and every outfit's. */
    public static List<String> drawn(NpcAppearance look) {
        return Stream.concat(Stream.of(look.skin(), look.eyes()),
                        look.outfits().values().stream().flatMap(outfit -> outfit.parts().values().stream()))
                .filter(PartPixels::isDrawnId).distinct().toList();
    }
}
