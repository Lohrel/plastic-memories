package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.npc.HeldFor;
import java.util.ArrayList;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.Container;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Moves items between two inventories (container -> NPC, NPC -> player). Food is what most of it
 * moves, but cooking also fetches raw ingredients and fuel, so what to take is a question the
 * caller answers.
 */
final class FoodTransfer {
    static final Predicate<ItemStack> FOOD = stack -> stack.has(DataComponents.FOOD);
    /**
     * Plain food, the kind sat down to: no golden apples, nothing that makes anyone ill or teleports
     * them, and nothing in a bowl or bottle that eating would have to hand back.
     */
    static final Predicate<ItemStack> MEAL = FOOD.and(stack -> {
        FoodProperties food = stack.get(DataComponents.FOOD);
        return food.effects().isEmpty()
                && food.usingConvertsTo().isEmpty()
                // A honey bottle hands its bottle back this way rather than through the food itself.
                && !stack.hasCraftingRemainingItem()
                && !stack.has(DataComponents.SUSPICIOUS_STEW_EFFECTS)
                && !stack.is(Items.CHORUS_FRUIT);
    });

    private FoodTransfer() {
    }

    static Result moveFood(Container source, Container destination, int destinationSlots, int maximumQuantity) {
        return move(source, destination, destinationSlots, maximumQuantity, FOOD);
    }

    static Result move(Container source, Container destination, int destinationSlots, int maximumQuantity,
                       Predicate<ItemStack> wanted) {
        return move(source, destination, destinationSlots, maximumQuantity, wanted, moved -> {
        });
    }

    /** @param onMoved told a copy of what moved, after it is in its new place */
    static Result move(Container source, Container destination, int destinationSlots, int maximumQuantity,
                       Predicate<ItemStack> wanted, Consumer<ItemStack> onMoved) {
        var plan = planMove(source, destination, destinationSlots, maximumQuantity, wanted);
        if (plan.result() == FoodTransferPlan.Result.NO_FOOD) {
            return new Result(FoodTransferPlan.Result.NO_FOOD, 0);
        }
        if (plan.result() == FoodTransferPlan.Result.INVENTORY_FULL) {
            return new Result(FoodTransferPlan.Result.INVENTORY_FULL, 0);
        }

        int sourceSlot = plan.sourceSlot().orElseThrow();
        ItemStack sourceStack = source.getItem(sourceSlot);
        if (sourceStack.isEmpty()
                || !wanted.test(sourceStack)
                || !source.canTakeItem(destination, sourceSlot, sourceStack)) {
            return new Result(FoodTransferPlan.Result.NO_FOOD, 0);
        }
        // Insert first, then remove only what actually fit, so a failure can never delete items.
        int inserted = insert(destination, destinationSlots, sourceStack, plan.quantity());
        if (inserted <= 0) {
            return new Result(FoodTransferPlan.Result.INVENTORY_FULL, 0);
        }
        ItemStack moved = sourceStack.copyWithCount(inserted);
        sourceStack.shrink(inserted);
        source.setChanged();
        onMoved.accept(moved);
        return new Result(FoodTransferPlan.Result.READY, inserted);
    }

    /**
     * Moves up to {@code maximumQuantity} wanted items, from as many stacks as it takes. READY when
     * anything moved; otherwise why nothing did.
     */
    static Result moveUpTo(Container source, Container destination, int destinationSlots, int maximumQuantity,
                           Predicate<ItemStack> wanted) {
        return moveUpTo(source, destination, destinationSlots, maximumQuantity, wanted, moved -> {
        });
    }

    static Result moveUpTo(Container source, Container destination, int destinationSlots, int maximumQuantity,
                           Predicate<ItemStack> wanted, Consumer<ItemStack> onMoved) {
        int moved = 0;
        Result last = new Result(FoodTransferPlan.Result.NO_FOOD, 0);
        while (moved < maximumQuantity) {
            last = move(source, destination, destinationSlots, maximumQuantity - moved, wanted, onMoved);
            if (last.result() != FoodTransferPlan.Result.READY) {
                break;
            }
            moved += last.quantity();
        }
        return moved > 0 ? new Result(FoodTransferPlan.Result.READY, moved) : last;
    }

    /**
     * As moveUpTo, from her pack, but only what she may hand over to this player (`HeldFor.Allowance`):
     * never what she holds for someone else. Insert first, then remove.
     */
    static Result moveAllowed(Container source, Container destination, int destinationSlots, int maximumQuantity,
                              Predicate<ItemStack> wanted, HeldFor.Allowance allowance, Consumer<ItemStack> onMoved) {
        int moved = 0;
        boolean full = false;
        for (int slot = 0; slot < source.getContainerSize() && moved < maximumQuantity; slot++) {
            ItemStack stack = source.getItem(slot);
            int spare = stack.isEmpty() || !wanted.test(stack) ? 0 : Math.min(stack.getCount(), allowance.left(stack));
            if (spare <= 0 || !source.canTakeItem(destination, slot, stack)) {
                continue;
            }
            int inserted = insert(destination, destinationSlots, stack, Math.min(spare, maximumQuantity - moved));
            if (inserted <= 0) {
                full = true;
                continue;
            }
            ItemStack given = stack.copyWithCount(inserted);
            allowance.use(stack, inserted);
            stack.shrink(inserted);
            source.setChanged();
            onMoved.accept(given);
            moved += inserted;
        }
        if (moved > 0) {
            return new Result(FoodTransferPlan.Result.READY, moved);
        }
        return new Result(full ? FoodTransferPlan.Result.INVENTORY_FULL : FoodTransferPlan.Result.NO_FOOD, 0);
    }

    /** One of the first wanted item she may hand this player, taken out of her pack; empty if none. */
    static ItemStack takeOneAllowed(Container container, Predicate<ItemStack> wanted, HeldFor.Allowance allowance) {
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (!stack.isEmpty() && wanted.test(stack) && allowance.left(stack) > 0) {
                allowance.use(stack, 1);
                return container.removeItem(slot, 1);
            }
        }
        return ItemStack.EMPTY;
    }

    /** The first wanted stack she may hand this player, to show in her hand; empty if none. */
    static ItemStack firstAllowed(Container container, Predicate<ItemStack> wanted, HeldFor.Allowance allowance) {
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (!stack.isEmpty() && wanted.test(stack) && allowance.left(stack) > 0) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /** How many wanted items the container holds. */
    static int count(Container container, Predicate<ItemStack> wanted) {
        int count = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (wanted.test(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    static boolean hasFood(Container container) {
        return has(container, FOOD);
    }

    static boolean has(Container container, Predicate<ItemStack> wanted) {
        return FoodPlanner.selectSlot(candidates(container, wanted)).isPresent();
    }

    static FoodTransferPlan planFoodMove(
            Container source, Container destination, int destinationSlots, int maximumQuantity) {
        return planMove(source, destination, destinationSlots, maximumQuantity, FOOD);
    }

    static FoodTransferPlan planMove(Container source, Container destination, int destinationSlots,
                                     int maximumQuantity, Predicate<ItemStack> wanted) {
        return FoodTransferPlanner.plan(
                candidates(source, wanted),
                sourceSlot -> destinationCapacity(destination, destinationSlots, source.getItem(sourceSlot)),
                maximumQuantity);
    }

    static ArrayList<FoodCandidate> foodCandidates(Container container) {
        return candidates(container, FOOD);
    }

    static ArrayList<FoodCandidate> candidates(Container container, Predicate<ItemStack> wanted) {
        int size = container.getContainerSize();
        var candidates = new ArrayList<FoodCandidate>(size);
        for (int slot = 0; slot < size; slot++) {
            ItemStack stack = container.getItem(slot);
            candidates.add(new FoodCandidate(slot, stack.getCount(), wanted.test(stack)));
        }
        return candidates;
    }

    /** How many more of this item the container has room for. */
    static int room(Container destination, ItemStack sample) {
        return destinationCapacity(destination, destination.getContainerSize(), sample);
    }

    private static int destinationCapacity(Container destination, int destinationSlots, ItemStack sample) {
        if (sample.isEmpty()) {
            return 0;
        }
        int capacity = 0;
        int slots = Math.min(destinationSlots, destination.getContainerSize());
        for (int slot = 0; slot < slots; slot++) {
            if (!destination.canPlaceItem(slot, sample)) {
                continue;
            }
            ItemStack existing = destination.getItem(slot);
            int slotMaximum = Math.min(sample.getMaxStackSize(), destination.getMaxStackSize(sample));
            if (existing.isEmpty()) {
                capacity += slotMaximum;
            } else if (ItemStack.isSameItemSameComponents(existing, sample)) {
                capacity += Math.max(0, slotMaximum - existing.getCount());
            }
        }
        return capacity;
    }

    /** Removes one of the first wanted item from a container and returns it, or empty if there is none. */
    static ItemStack takeOne(Container container, Predicate<ItemStack> wanted) {
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            if (wanted.test(container.getItem(slot))) {
                return container.removeItem(slot, 1);
            }
        }
        return ItemStack.EMPTY;
    }

    /** Puts a stack we already hold into a container. Returns how many of it fitted. */
    static int insertInto(Container destination, ItemStack stack) {
        return insert(destination, destination.getContainerSize(), stack, stack.getCount());
    }

    /** Tops up matching stacks first, then uses empty slots. Returns how many items were placed. */
    private static int insert(Container destination, int destinationSlots, ItemStack sample, int requested) {
        int remaining = requested;
        int slots = Math.min(destinationSlots, destination.getContainerSize());
        for (int slot = 0; slot < slots && remaining > 0; slot++) {
            ItemStack existing = destination.getItem(slot);
            if (existing.isEmpty()
                    || !destination.canPlaceItem(slot, sample)
                    || !ItemStack.isSameItemSameComponents(existing, sample)) {
                continue;
            }
            int slotMaximum = Math.min(existing.getMaxStackSize(), destination.getMaxStackSize(existing));
            int moved = Math.min(remaining, Math.max(0, slotMaximum - existing.getCount()));
            existing.grow(moved);
            remaining -= moved;
        }
        for (int slot = 0; slot < slots && remaining > 0; slot++) {
            if (!destination.getItem(slot).isEmpty() || !destination.canPlaceItem(slot, sample)) {
                continue;
            }
            int slotMaximum = Math.min(sample.getMaxStackSize(), destination.getMaxStackSize(sample));
            int moved = Math.min(remaining, slotMaximum);
            destination.setItem(slot, sample.copyWithCount(moved));
            remaining -= moved;
        }
        int inserted = requested - remaining;
        if (inserted > 0) {
            destination.setChanged();
        }
        return inserted;
    }

    record Result(FoodTransferPlan.Result result, int quantity) {
    }
}
