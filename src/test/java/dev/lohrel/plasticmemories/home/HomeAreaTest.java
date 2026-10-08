package dev.lohrel.plasticmemories.home;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

/** Each kind of thing has one area of her home (ADR 025), and she looks for it there only. */
final class HomeAreaTest {
    @Test
    void foodIsInTheKitchenClothesInTheBedroomTheRestInStorage() {
        assertEquals(HomeArea.KITCHEN, HomeArea.of(new ItemStack(Items.APPLE)));
        assertEquals(HomeArea.KITCHEN, HomeArea.of(new ItemStack(Items.COOKED_BEEF)));
        assertEquals(HomeArea.BEDROOM, HomeArea.of(new ItemStack(Items.IRON_CHESTPLATE)));
        assertEquals(HomeArea.BEDROOM, HomeArea.of(new ItemStack(Items.LEATHER_BOOTS)));
        assertEquals(HomeArea.STORAGE, HomeArea.of(new ItemStack(Items.IRON_INGOT)));
        assertEquals(HomeArea.STORAGE, HomeArea.of(new ItemStack(Items.IRON_PICKAXE)));
        assertEquals(HomeArea.STORAGE, HomeArea.of(new ItemStack(Items.OAK_LOG)));
        assertEquals(HomeArea.STORAGE, HomeArea.of(new ItemStack(Items.WHEAT_SEEDS)));
        assertEquals(HomeArea.STORAGE, HomeArea.of(new ItemStack(Items.IRON_HORSE_ARMOR)), "the horse's, not hers");
        assertEquals(HomeArea.STORAGE, HomeArea.of(new ItemStack(Items.WOLF_ARMOR)));
    }
}
