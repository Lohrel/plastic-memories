package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

/**
 * A furnace burns lava buckets, coal blocks, boats and wooden swords. An NPC sent to cook one meal
 * should not, so what counts as fuel here is narrower than what the game will accept. The burn
 * times below are the game's own.
 */
final class CookingRecipesTest {
    @Test
    void ordinaryFuelIsWorthBurning() {
        assertTrue(CookingRecipes.worthBurning(1600, false, false, false), "coal");
        assertTrue(CookingRecipes.worthBurning(300, false, false, false), "planks");
        assertTrue(CookingRecipes.worthBurning(100, false, false, false), "a stick");
    }

    @Test
    void aMealIsNotWorthADaysFuel() {
        assertFalse(CookingRecipes.worthBurning(20_000, false, true, false), "a lava bucket");
        assertFalse(CookingRecipes.worthBurning(16_000, false, false, false), "a block of coal");
    }

    @Test
    void nobodysToolsOrDinnerGoInTheFire() {
        assertFalse(CookingRecipes.worthBurning(200, true, false, false), "a wooden pickaxe");
        assertFalse(CookingRecipes.worthBurning(300, false, false, true), "anything edible");
    }

    @Test
    void whatCannotBurnIsNotFuel() {
        assertFalse(CookingRecipes.worthBurning(0, false, false, false));
        assertFalse(CookingRecipes.worthBurning(-1, false, false, false));
    }

    /** Fishing and chopping both hand items to an NPC whose pockets may already be full. */
    @Test
    void insertingReportsWhatActuallyFitted() {
        SimpleContainer nearlyFull = new SimpleContainer(new ItemStack(Items.COD, 63));

        int inserted = FoodTransfer.insertInto(nearlyFull, new ItemStack(Items.COD, 5));

        assertEquals(1, inserted, "only one more cod fits on a stack of 63");
    }
}
