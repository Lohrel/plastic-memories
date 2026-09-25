package dev.lohrel.plasticmemories.client;

import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Names items for the prompt from this client's own game, in the player's language (ADR 025): the
 * server only sends ids, so it can never write prompt text through an item's name. An id this game
 * does not know gets no name and is left out.
 */
final class ClientItemNames {
    private static final int MAX_NAME_LENGTH = 64;

    private ClientItemNames() {
    }

    static Optional<String> name(String itemId) {
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        if (id == null) {
            return Optional.empty();
        }
        return BuiltInRegistries.ITEM.getOptional(id)
                .map(item -> clean(new ItemStack(item).getHoverName().getString()))
                .filter(named -> !named.isEmpty());
    }

    /**
     * A server's resource pack can rename items with any text: a name is a name, one line, not an
     * instruction. Control characters out, cut to a name's length.
     */
    static String clean(String name) {
        String oneLine = name.replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").strip();
        return oneLine.length() <= MAX_NAME_LENGTH ? oneLine : oneLine.substring(0, MAX_NAME_LENGTH).strip();
    }
}
