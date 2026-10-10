package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.npc.NpcHandle;
import java.util.function.Predicate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.ItemAbilities;

/** The tools a task needs in her hand (ADR 027 §1), known by what they can do, so modded ones count too. */
final class NpcTools {
    private NpcTools() {
    }

    static boolean axe(ItemStack stack) {
        return stack.canPerformAction(ItemAbilities.AXE_DIG);
    }

    static boolean rod(ItemStack stack) {
        return stack.canPerformAction(ItemAbilities.FISHING_ROD_CAST);
    }

    /** Whether she has one, in her pack or her off hand, without taking it up. */
    static boolean has(NpcHandle npc, Predicate<ItemStack> what) {
        Container pack = npc.inventory();
        for (int slot = 0; slot < pack.getContainerSize(); slot++) {
            ItemStack stack = pack.getItem(slot);
            if (!stack.isEmpty() && what.test(stack)) {
                return true;
            }
        }
        ItemStack offhand = npc.entity().getItemBySlot(EquipmentSlot.OFFHAND);
        return !offhand.isEmpty() && what.test(offhand);
    }

    /** An axe of her own: never one she holds for a player (HeldFor.ownOne). */
    static Predicate<ItemStack> ownAxe(NpcHandle npc) {
        return stack -> axe(stack) && npc.heldFor().ownOne(stack, npc.inventory());
    }

    static Predicate<ItemStack> ownRod(NpcHandle npc) {
        return stack -> rod(stack) && npc.heldFor().ownOne(stack, npc.inventory());
    }

    /**
     * Wears the tool she works with as a player's wears (Unbreaking applies); worn out, it breaks. In her
     * hand the game shows the break; one used where it lies in an inventory (MCA's villagers) is heard.
     */
    static void wear(NpcHandle npc, ItemStack tool, int amount) {
        Mob body = npc.entity();
        if (body.getMainHandItem() == tool) {
            tool.hurtAndBreak(amount, body, EquipmentSlot.MAINHAND);
        } else if (body.level() instanceof ServerLevel level) {
            tool.hurtAndBreak(amount, level, body, broken -> level.playSound(null, body.blockPosition(),
                    SoundEvents.ITEM_BREAK, body.getSoundSource(), 0.8f, 0.8f + level.random.nextFloat() * 0.4f));
        }
    }
}
