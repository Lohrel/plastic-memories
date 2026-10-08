package dev.lohrel.plasticmemories.home;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.AnimalArmorItem;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

/**
 * The named parts of a home (ADR 021). Where she looks for things follows the area (ADR 025): food in
 * the kitchen, clothes in the bedroom. Saved by name: constants may be added but never renamed.
 */
public enum HomeArea {
    KITCHEN,
    STORAGE,
    BEDROOM,
    BATHROOM;

    /**
     * The one area a thing is kept in, and looked for in (ADR 025): food in the kitchen, what she or the
     * player wears in the bedroom, everything else in storage. Nothing falls back to another area.
     */
    public static HomeArea of(ItemStack stack) {
        if (stack.has(DataComponents.FOOD)) {
            return KITCHEN;
        }
        // Horse and wolf armour are armour too, but the animal's, kept with the rest.
        return stack.getItem() instanceof ArmorItem && !(stack.getItem() instanceof AnimalArmorItem) ? BEDROOM : STORAGE;
    }
}
