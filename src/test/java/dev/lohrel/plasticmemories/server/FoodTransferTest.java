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

    /** Sitting down to eat together, she eats a meal: not the golden apple, not the rotten flesh. */
    @Test
    void aMealIsPlainFood() {
        assertTrue(FoodTransfer.MEAL.test(new ItemStack(Items.BREAD)));
        assertTrue(FoodTransfer.MEAL.test(new ItemStack(Items.COOKED_BEEF)));
        assertFalse(FoodTransfer.MEAL.test(new ItemStack(Items.GOLDEN_APPLE)));
        assertFalse(FoodTransfer.MEAL.test(new ItemStack(Items.ROTTEN_FLESH)));
        assertFalse(FoodTransfer.MEAL.test(new ItemStack(Items.STONE)));
        assertFalse(FoodTransfer.MEAL.test(new ItemStack(Items.SUSPICIOUS_STEW)), "effects of its own");
        assertFalse(FoodTransfer.MEAL.test(new ItemStack(Items.CHORUS_FRUIT)), "teleports whoever eats it");
        assertFalse(FoodTransfer.MEAL.test(new ItemStack(Items.MUSHROOM_STEW)), "the bowl would be lost");
        assertFalse(FoodTransfer.MEAL.test(new ItemStack(Items.HONEY_BOTTLE)), "the bottle would be lost");
    }

    @Test
    void eatingTakesExactlyOne() {
        SimpleContainer pockets = new SimpleContainer(
                new ItemStack(Items.GOLDEN_APPLE, 1), new ItemStack(Items.BREAD, 3));

        ItemStack eaten = FoodTransfer.takeOne(pockets, FoodTransfer.MEAL);

        assertTrue(eaten.is(Items.BREAD));
        assertEquals(1, eaten.getCount());
        assertEquals(2, pockets.getItem(1).getCount());
        assertEquals(1, pockets.getItem(0).getCount(), "the golden apple is left alone");
        assertTrue(FoodTransfer.takeOne(new SimpleContainer(2), FoodTransfer.MEAL).isEmpty());
    }

    /** Twelve apples asked for, kept in stacks of five: she takes from as many stacks as it needs. */
    @Test
    void takesUpToTheCountFromSeveralStacks() {
        SimpleContainer chest = new SimpleContainer(new ItemStack(Items.APPLE, 5), new ItemStack(Items.STONE, 64),
                new ItemStack(Items.APPLE, 5), new ItemStack(Items.APPLE, 5));
        SimpleContainer pockets = new SimpleContainer(9);

        FoodTransfer.Result taken = FoodTransfer.moveUpTo(
                chest, pockets, pockets.getContainerSize(), 12, stack -> stack.is(Items.APPLE));

        assertEquals(FoodTransferPlan.Result.READY, taken.result());
        assertEquals(12, taken.quantity());
        assertEquals(3, FoodTransfer.count(chest, stack -> stack.is(Items.APPLE)));
        assertEquals(12, FoodTransfer.count(pockets, stack -> stack.is(Items.APPLE)));
    }

    /** Fewer there than asked: all there is. Room for fewer: what fits, and the rest stays put. */
    @Test
    void takesWhatThereIsAndWhatFits() {
        SimpleContainer chest = new SimpleContainer(new ItemStack(Items.APPLE, 3));
        SimpleContainer pockets = new SimpleContainer(9);
        assertEquals(3, FoodTransfer.moveUpTo(chest, pockets, 9, 12, stack -> stack.is(Items.APPLE)).quantity());

        SimpleContainer full = new SimpleContainer(new ItemStack(Items.APPLE, 60), new ItemStack(Items.STONE, 64));
        SimpleContainer more = new SimpleContainer(new ItemStack(Items.APPLE, 10));
        FoodTransfer.Result fitted = FoodTransfer.moveUpTo(more, full, 2, 10, stack -> stack.is(Items.APPLE));
        assertEquals(4, fitted.quantity());
        assertEquals(6, more.getItem(0).getCount(), "what did not fit is still there");

        assertEquals(FoodTransferPlan.Result.NO_FOOD,
                FoodTransfer.moveUpTo(new SimpleContainer(2), pockets, 9, 4, stack -> stack.is(Items.APPLE)).result());
    }
}
