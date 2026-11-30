package dev.lohrel.plasticmemories.server;

import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;

/**
 * What she brings when asked for food with nothing named (ADR 033 §2.4, §2.5): something ready to eat,
 * never raw, two of a light thing or one of a filling one, a light one if there is one.
 */
final class Snacks {
    /** Hunger points up to this is light (an apple is 4); more is filling (bread is 5). */
    static final int LIGHT_UP_TO = 4;

    private Snacks() {
    }

    /**
     * Ready to eat as it is: a plain meal ({@link FoodTransfer#MEAL}: nothing that makes anyone ill,
     * nothing in a bowl or bottle), and nothing a furnace would cook first, raw meat and fish above all.
     */
    static Predicate<ItemStack> ready(ServerLevel level) {
        return FoodTransfer.MEAL.and(stack -> !CookingRecipes.isRawFood(level, stack));
    }

    static boolean light(ItemStack food) {
        FoodProperties properties = food.get(DataComponents.FOOD);
        return properties != null && properties.nutrition() <= LIGHT_UP_TO;
    }

    /** Two of a light thing, one of a filling one. */
    static int count(ItemStack food) {
        return light(food) ? 2 : 1;
    }

    /** The snack to bring among what she can get, in the order she would find it: a light one first. */
    static Optional<ItemStack> choose(List<ItemStack> found) {
        return found.stream().filter(Snacks::light).findFirst().or(() -> found.stream().findFirst());
    }
}
