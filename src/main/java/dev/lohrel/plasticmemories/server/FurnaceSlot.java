package dev.lohrel.plasticmemories.server;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

/**
 * One slot of a furnace, seen as a container of its own, so ingredients go where ingredients go and
 * fuel goes where fuel goes. The transfer code fills whatever slots it is given, and a furnace
 * cares very much which.
 */
final class FurnaceSlot implements Container {
    private final AbstractFurnaceBlockEntity furnace;
    private final int slot;

    FurnaceSlot(AbstractFurnaceBlockEntity furnace, int slot) {
        this.furnace = furnace;
        this.slot = slot;
    }

    @Override
    public int getContainerSize() {
        return 1;
    }

    @Override
    public boolean isEmpty() {
        return furnace.getItem(slot).isEmpty();
    }

    @Override
    public ItemStack getItem(int index) {
        return furnace.getItem(slot);
    }

    @Override
    public ItemStack removeItem(int index, int count) {
        return furnace.removeItem(slot, count);
    }

    @Override
    public ItemStack removeItemNoUpdate(int index) {
        return furnace.removeItemNoUpdate(slot);
    }

    @Override
    public void setItem(int index, ItemStack stack) {
        furnace.setItem(slot, stack);
    }

    @Override
    public void setChanged() {
        furnace.setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return furnace.stillValid(player);
    }

    @Override
    public void clearContent() {
        furnace.setItem(slot, ItemStack.EMPTY);
    }
}
