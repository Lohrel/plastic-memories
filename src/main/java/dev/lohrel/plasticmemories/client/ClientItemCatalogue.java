package dev.lohrel.plasticmemories.client;

import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.skill.ItemOrders;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What this client's game knows of an item, for reading which one the player asked for (ADR 025):
 * its name in the player's language, then in English from its id ("iron_ingot", iron ingot), whether
 * it is one of a kind, and where it is kept. Item names are read on the client's own thread.
 */
final class ClientItemCatalogue implements ItemOrders.Catalogue {
    static final ClientItemCatalogue INSTANCE = new ClientItemCatalogue();

    private ClientItemCatalogue() {
    }

    @Override
    public List<String> names(String itemId) {
        return ClientItemNames.name(itemId)
                .map(named -> List.of(named, english(itemId)))
                .orElse(List.of());
    }

    @Override
    public boolean single(String itemId) {
        return item(itemId).map(item -> new ItemStack(item).getMaxStackSize() == 1).orElse(false);
    }

    @Override
    public HomeArea area(String itemId) {
        return item(itemId).map(item -> HomeArea.of(new ItemStack(item))).orElse(HomeArea.STORAGE);
    }

    private static String english(String itemId) {
        return itemId.substring(itemId.indexOf(':') + 1).replace('_', ' ').replace('/', ' ').toLowerCase(Locale.ROOT);
    }

    private static Optional<Item> item(String itemId) {
        ResourceLocation id = ResourceLocation.tryParse(itemId);
        return id == null ? Optional.empty()
                : BuiltInRegistries.ITEM.getOptional(id).filter(item -> item != Items.AIR);
    }
}
