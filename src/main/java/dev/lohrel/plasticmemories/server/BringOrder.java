package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.skill.ItemOrder;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What she is to bring (ADR 025), from a client's {@link ItemOrder} checked against this server's own
 * items: what counts, how many, and the one area of her home she looks in.
 *
 * @param noneThere the answer when there are none: no food, or none of that item
 * @param snack     a snack still to choose from what she finds (ADR 033 §2.4): {@code wanted} is what
 *                  may be chosen, and {@link #snackOf} makes the order once she has chosen
 */
record BringOrder(Predicate<ItemStack> wanted, int count, HomeArea area, SkillResultCode noneThere,
                  boolean snack) {
    BringOrder(Predicate<ItemStack> wanted, int count, HomeArea area, SkillResultCode noneThere) {
        this(wanted, count, area, noneThere, false);
    }

    /** "Bring me food" with nothing named: a snack, chosen from what is ready to eat (ADR 033 §2). */
    static BringOrder snack(Predicate<ItemStack> ready) {
        return new BringOrder(ready, 1, HomeArea.KITCHEN, SkillResultCode.NO_FOOD, true);
    }

    /** The snack she chose: two of a light thing, one of a filling one, all of the same kind. */
    static BringOrder snackOf(ItemStack chosen) {
        return new BringOrder(stack -> stack.is(chosen.getItem()), Snacks.count(chosen), HomeArea.KITCHEN,
                SkillResultCode.NO_FOOD);
    }

    /** A number of things to eat, none named ("bring me three things to eat"): that many, ready to eat. */
    static BringOrder anyFood(Predicate<ItemStack> ready, int count) {
        return new BringOrder(ready, count, HomeArea.KITCHEN, SkillResultCode.NO_FOOD);
    }

    /** One plain meal, ready to eat, to sit down and eat together. */
    static BringOrder meal(Predicate<ItemStack> ready) {
        return new BringOrder(ready, 1, HomeArea.KITCHEN, SkillResultCode.NO_FOOD);
    }

    /**
     * GIVE_FOOD: a snack (""), a number of things ready to eat (a count alone), or one food by id, as
     * named, raw or not (ADR 033 §2.6); nothing that is not food.
     *
     * @param ready what counts as ready to eat in this world ({@link Snacks#ready})
     */
    static Optional<BringOrder> food(String detail, Predicate<ItemStack> ready) {
        if (detail.isEmpty()) {
            return Optional.of(snack(ready));
        }
        return ItemOrder.parse(detail).flatMap(order -> order.anyOfKind()
                ? Optional.of(anyFood(ready, order.count()))
                : item(order).filter(bring -> bring.area() == HomeArea.KITCHEN));
    }

    /** FETCH_ITEM: one item that exists here, looked for in the area its kind is kept in. */
    static Optional<BringOrder> item(String detail) {
        return ItemOrder.parse(detail).filter(order -> !order.anyOfKind()).flatMap(BringOrder::item);
    }

    private static Optional<BringOrder> item(ItemOrder order) {
        ResourceLocation id = ResourceLocation.tryParse(order.itemId());
        Optional<Item> item = id == null ? Optional.empty()
                : BuiltInRegistries.ITEM.getOptional(id).filter(found -> found != Items.AIR);
        return item.map(found -> new BringOrder(stack -> stack.is(found), order.count(),
                HomeArea.of(new ItemStack(found)), SkillResultCode.NO_ITEM));
    }
}
