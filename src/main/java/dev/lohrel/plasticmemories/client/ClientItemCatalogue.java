package dev.lohrel.plasticmemories.client;

import com.mojang.logging.LogUtils;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.skill.ItemCatalogue;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.EntityBlock;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.slf4j.Logger;

/**
 * This client's own game, written down as an {@link ItemCatalogue} for reading which item the player
 * asked for (ADR 025, 026): each item's name in the player's language, then in English from its id
 * ("iron_ingot", iron ingot), whether it is one of a kind, where it is kept. Built on the game's thread,
 * where item names are read, once per language and resource reload; then read on any thread.
 */
@EventBusSubscriber(modid = PlasticMemories.MOD_ID, value = Dist.CLIENT)
final class ClientItemCatalogue {
    private static final Logger LOGGER = LogUtils.getLogger();

    private static ItemCatalogue cached;
    private static String cachedLanguage;

    private ClientItemCatalogue() {
    }

    /** The game's thread only: item names come from its language and resource packs. */
    static ItemCatalogue snapshot() {
        String language = Minecraft.getInstance().getLanguageManager().getSelected();
        if (cached == null || !language.equals(cachedLanguage)) {
            cached = build();
            cachedLanguage = language;
        }
        return cached;
    }

    /** Written down as the player joins a world, rather than on their first request for something. */
    @SubscribeEvent
    static void joined(ClientPlayerNetworkEvent.LoggingIn event) {
        Minecraft.getInstance().execute(ClientItemCatalogue::snapshot);
    }

    /** A resource pack can rename items: the next request builds the list again. */
    @SubscribeEvent
    static void reloads(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) resources -> cached = null);
    }

    private static ItemCatalogue build() {
        List<ItemCatalogue.Item> items = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            Item item = BuiltInRegistries.ITEM.get(id);
            if (item == Items.AIR) {
                continue;
            }
            try {
                Optional<String> name = ClientItemNames.name(id.toString());
                if (name.isEmpty()) {
                    continue;
                }
                ItemStack one = new ItemStack(item);
                items.add(new ItemCatalogue.Item(id.toString(), List.of(name.get(), english(id)),
                        one.getMaxStackSize() == 1, HomeArea.of(one),
                        item instanceof BlockItem block && block.getBlock() instanceof EntityBlock));
            } catch (RuntimeException broken) {
                // A mod's item whose name or components cannot be read here is left out, not the whole list.
                LOGGER.debug("Plastic Memories: left {} out of the item names: {}", id, broken.toString());
            }
        }
        return new ItemCatalogue(items);
    }

    private static String english(ResourceLocation id) {
        return id.getPath().replace('_', ' ').replace('/', ' ').toLowerCase(Locale.ROOT);
    }
}
