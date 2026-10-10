package dev.lohrel.plasticmemories.inventory;

import net.minecraft.world.Container;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * What she wears and holds in her off hand, as a container her inventory screen can show (ADR 027 §1):
 * her own equipment slots, so armour she wears protects her and is seen on her.
 */
final class NpcEquipment implements Container {
    /** In the order the screen shows them, top to bottom. */
    static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.OFFHAND};

    private final Mob npc;

    NpcEquipment(Mob npc) {
        this.npc = npc;
    }

    static int indexOf(EquipmentSlot slot) {
        for (int index = 0; index < SLOTS.length; index++) {
            if (SLOTS[index] == slot) {
                return index;
            }
        }
        throw new IllegalArgumentException("not shown: " + slot);
    }

    @Override
    public int getContainerSize() {
        return SLOTS.length;
    }

    @Override
    public boolean isEmpty() {
        for (EquipmentSlot slot : SLOTS) {
            if (!npc.getItemBySlot(slot).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int index) {
        return npc.getItemBySlot(SLOTS[index]);
    }

    @Override
    public ItemStack removeItem(int index, int count) {
        ItemStack worn = getItem(index);
        if (worn.isEmpty() || count <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = worn.split(count);
        // Set again so the change is seen: her armour and what others see her wearing follow it.
        npc.setItemSlot(SLOTS[index], worn);
        return taken;
    }

    @Override
    public ItemStack removeItemNoUpdate(int index) {
        ItemStack worn = getItem(index);
        npc.setItemSlot(SLOTS[index], ItemStack.EMPTY);
        return worn;
    }

    @Override
    public void setItem(int index, ItemStack stack) {
        npc.setItemSlot(SLOTS[index], stack);
    }

    @Override
    public void setChanged() {
    }

    @Override
    public boolean stillValid(Player player) {
        return npc.isAlive();
    }

    @Override
    public void clearContent() {
        for (EquipmentSlot slot : SLOTS) {
            npc.setItemSlot(slot, ItemStack.EMPTY);
        }
    }
}
