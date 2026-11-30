package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

final class SnacksTest {
    @Test
    void lightThingsComeInTwosFillingOnesAlone() {
        for (var light : List.of(Items.APPLE, Items.COOKIE, Items.CARROT, Items.SWEET_BERRIES, Items.MELON_SLICE,
                Items.DRIED_KELP, Items.BEETROOT)) {
            assertEquals(2, Snacks.count(new ItemStack(light)), light.toString());
        }
        for (var filling : List.of(Items.BREAD, Items.BAKED_POTATO, Items.COOKED_BEEF, Items.PUMPKIN_PIE,
                Items.GOLDEN_CARROT)) {
            assertEquals(1, Snacks.count(new ItemStack(filling)), filling.toString());
        }
    }

    @Test
    void aLightSnackIsChosenFirst() {
        ItemStack bread = new ItemStack(Items.BREAD, 3);
        ItemStack apple = new ItemStack(Items.APPLE, 2);
        assertTrue(Snacks.choose(List.of(bread, apple)).orElseThrow() == apple);
    }

    @Test
    void otherwiseTheFirstFound() {
        ItemStack bread = new ItemStack(Items.BREAD);
        ItemStack steak = new ItemStack(Items.COOKED_BEEF);
        assertTrue(Snacks.choose(List.of(bread, steak)).orElseThrow() == bread);
        assertTrue(Snacks.choose(List.of()).isEmpty());
    }
}
