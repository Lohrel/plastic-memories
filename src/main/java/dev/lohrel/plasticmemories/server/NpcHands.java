package dev.lohrel.plasticmemories.server;

import java.util.function.Predicate;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/** What an NPC visibly carries: the first thing in its pockets that the task is about. */
final class NpcHands {
    private NpcHands() {
    }

    static ItemStack first(Container inventory, Predicate<ItemStack> wanted) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (!stack.isEmpty() && wanted.test(stack)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
