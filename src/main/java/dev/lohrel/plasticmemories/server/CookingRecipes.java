package dev.lohrel.plasticmemories.server;

import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;

/**
 * What a furnace makes of an item, and what keeps it burning. The game's own recipes answer both,
 * so a modded ingredient or fuel works here without the mod knowing anything about it.
 */
public final class CookingRecipes {
    /** Eight items' worth of smelting. Coal is 1600; a coal block is 16000 and a lava bucket 20000. */
    private static final int MOST_FUEL_WORTH_BURNING = 1600;

    private CookingRecipes() {
    }

    /** What comes out of the furnace, or empty when the item does not smelt into anything. */
    static ItemStack smeltedResult(ServerLevel level, ItemStack raw) {
        if (raw.isEmpty()) {
            return ItemStack.EMPTY;
        }
        Optional<ItemStack> result = level.getRecipeManager()
                .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(raw), level)
                .map(recipe -> recipe.value().getResultItem(level.registryAccess()));
        return result.orElse(ItemStack.EMPTY);
    }

    /** Raw food: something a furnace turns into something edible. Ore is not dinner. */
    public static boolean isRawFood(ServerLevel level, ItemStack stack) {
        return smeltedResult(level, stack).has(DataComponents.FOOD);
    }

    static boolean isFuel(ItemStack stack) {
        return !stack.isEmpty() && stack.getBurnTime(RecipeType.SMELTING) > 0;
    }

    /**
     * Fuel the NPC is willing to burn for one meal. The furnace itself accepts lava buckets, coal
     * blocks, boats and wooden swords; feeding a twenty-thousand-tick bucket to a steak, or burning
     * a tool someone was keeping, is obedient rather than sensible.
     */
    static boolean isSensibleFuel(ServerLevel level, ItemStack stack) {
        return !stack.isEmpty()
                && worthBurning(stack.getBurnTime(RecipeType.SMELTING),
                        stack.isDamageableItem(),
                        stack.getItem().hasCraftingRemainingItem(),
                        stack.has(DataComponents.FOOD))
                && !isRawFood(level, stack);
    }

    /**
     * The rule itself, away from the game so it can be argued with. A lava bucket is twenty
     * thousand ticks and comes back as an empty bucket; a coal block is sixteen thousand; a wooden
     * sword is someone's tool. None of them are what you reach for to grill one steak.
     */
    static boolean worthBurning(int burnTime, boolean damageable, boolean hasRemainder, boolean edible) {
        return burnTime > 0 && burnTime <= MOST_FUEL_WORTH_BURNING && !damageable && !hasRemainder && !edible;
    }
}
