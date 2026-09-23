package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

/** Cooking fetches fuel as well as food, so what to take is the caller's choice. */
final class FoodTransferTest {
    @Test
    void takesOnlyWhatWasAskedFor() {
        SimpleContainer chest = new SimpleContainer(
                new ItemStack(Items.COAL, 8), new ItemStack(Items.BREAD, 3), new ItemStack(Items.STONE, 64));
        SimpleContainer pockets = new SimpleContainer(9);

        FoodTransfer.Result fuel = FoodTransfer.move(
                chest, pockets, pockets.getContainerSize(), 2, stack -> stack.is(Items.COAL));

        assertEquals(2, fuel.quantity());
        assertEquals(6, chest.getItem(0).getCount(), "only what was taken leaves the chest");
        assertTrue(FoodTransfer.has(pockets, stack -> stack.is(Items.COAL)));
        assertFalse(FoodTransfer.hasFood(pockets), "the bread was not asked for");
    }

    /**
     * The NPC cooked a steak while carrying a golden apple the player had given her, and handed
     * back the apple: it was food, it was not raw, and it sat in an earlier slot. A delivery has to
     * name the item it means.
     */
    @Test
    void deliveringAMealIgnoresTheNpcsOwnFood() {
        SimpleContainer pockets = new SimpleContainer(
                new ItemStack(Items.GOLDEN_APPLE, 1), new ItemStack(Items.COOKED_BEEF, 2));
        SimpleContainer playerInventory = new SimpleContainer(9);

        FoodTransfer.Result delivered = FoodTransfer.move(
                pockets, playerInventory, playerInventory.getContainerSize(), 2,
                stack -> stack.is(Items.COOKED_BEEF));

        assertEquals(2, delivered.quantity());
        assertEquals(Items.GOLDEN_APPLE, pockets.getItem(0).getItem(), "her gift stays hers");
        assertEquals(1, pockets.getItem(0).getCount());
        assertTrue(playerInventory.hasAnyMatching(stack -> stack.is(Items.COOKED_BEEF)));
        assertFalse(playerInventory.hasAnyMatching(stack -> stack.is(Items.GOLDEN_APPLE)));
    }

    @Test
    void nothingMatchingMeansNothingMoves() {
        SimpleContainer chest = new SimpleContainer(new ItemStack(Items.STONE, 64));
        SimpleContainer pockets = new SimpleContainer(9);

        FoodTransfer.Result result = FoodTransfer.move(
                chest, pockets, pockets.getContainerSize(), 4, stack -> stack.is(Items.COAL));

        assertEquals(FoodTransferPlan.Result.NO_FOOD, result.result());
        assertEquals(64, chest.getItem(0).getCount());
    }

    /** Insert first, remove second: a full destination must never swallow the items. */
    @Test
    void afullDestinationLosesNothing() {
        SimpleContainer chest = new SimpleContainer(new ItemStack(Items.BREAD, 5));
        SimpleContainer pockets = new SimpleContainer(new ItemStack(Items.STONE, 64));

        FoodTransfer.Result result = FoodTransfer.moveFood(chest, pockets, pockets.getContainerSize(), 4);

        assertEquals(FoodTransferPlan.Result.INVENTORY_FULL, result.result());
        assertEquals(5, chest.getItem(0).getCount(), "the bread is still in the chest");
    }
}
