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
 */
record BringOrder(Predicate<ItemStack> wanted, int count, HomeArea area, SkillResultCode noneThere) {
    /** "Bring me food" with no number: as many as she has always brought. */
    static final int SOME = 4;

    static BringOrder anyFood(int count) {
        return new BringOrder(FoodTransfer.FOOD, count, HomeArea.KITCHEN, SkillResultCode.NO_FOOD);
    }

    /** One plain meal, to sit down and eat together. */
    static BringOrder meal() {
        return new BringOrder(FoodTransfer.MEAL, 1, HomeArea.KITCHEN, SkillResultCode.NO_FOOD);
    }

    /** GIVE_FOOD: any food ("", or a count alone), or one food by id; nothing that is not food. */
    static Optional<BringOrder> food(String detail) {
        if (detail.isEmpty()) {
            return Optional.of(anyFood(SOME));
        }
        return ItemOrder.parse(detail).flatMap(order -> order.anyOfKind()
                ? Optional.of(anyFood(order.count()))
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
