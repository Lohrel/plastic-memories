package dev.lohrel.plasticmemories.inventory;

import dev.lohrel.plasticmemories.entity.PlasticNpc;
import java.util.function.Predicate;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Her inventory, laid out as a player's (ADR 027 §1): what she wears and holds in her off hand, her
 * pack's main rows and hotbar, and the player's own inventory below, to give her things and take them.
 * Who may open it, and while they stay near her, is the server's to say (`NpcInventoryAccess`).
 */
public final class NpcInventoryMenu extends AbstractContainerMenu {
    public static final int EQUIPMENT = NpcEquipment.SLOTS.length;
    public static final int PACK = 36;
    private static final int HERS = EQUIPMENT + PACK;
    private static final int PLAYERS = 36;
    /** How near she must stay, as for a chest: about a reach and a half. */
    private static final double NEAR_SQUARED = 8.0 * 8.0;
    private static final ResourceLocation[] EMPTY_ARMOUR = {InventoryMenu.EMPTY_ARMOR_SLOT_HELMET,
            InventoryMenu.EMPTY_ARMOR_SLOT_CHESTPLATE, InventoryMenu.EMPTY_ARMOR_SLOT_LEGGINGS,
            InventoryMenu.EMPTY_ARMOR_SLOT_BOOTS, InventoryMenu.EMPTY_ARMOR_SLOT_SHIELD};

    private final PlasticNpc npc;
    private final Predicate<Player> allowed;
    /** Whether this is the server's menu on her own things, which she stands still for while it is open. */
    private final boolean hers;

    /**
     * On the server: her own equipment and pack, for as long as the player stays near and {@code allowed}
     * says they may (`NpcInventoryAccess`, asked every tick).
     */
    public NpcInventoryMenu(int id, Inventory player, PlasticNpc npc, Predicate<Player> allowed) {
        this(id, player, npc, new NpcEquipment(npc), npc.inventory(), allowed, true);
        npc.inventoryOpened();
    }

    /** On the client: empty containers of the same shape, which the server fills slot by slot. */
    static NpcInventoryMenu client(int id, Inventory player, RegistryFriendlyByteBuf extra) {
        int entityId = extra.readVarInt();
        PlasticNpc npc = player.player.level().getEntity(entityId) instanceof PlasticNpc found ? found : null;
        return new NpcInventoryMenu(id, player, npc, new SimpleContainer(EQUIPMENT), new SimpleContainer(PACK),
                viewer -> true, false);
    }

    private NpcInventoryMenu(int id, Inventory player, PlasticNpc npc, Container equipment, Container pack,
                             Predicate<Player> allowed, boolean hers) {
        super(NpcMenus.NPC_INVENTORY.get(), id);
        this.npc = npc;
        this.allowed = allowed;
        this.hers = hers;
        Player viewer = player.player;
        for (int index = 0; index < EQUIPMENT; index++) {
            EquipmentSlot worn = NpcEquipment.SLOTS[index];
            ResourceLocation empty = EMPTY_ARMOUR[index];
            addSlot(new Slot(equipment, index, -18, 18 + index * 18 + (worn == EquipmentSlot.OFFHAND ? 4 : 0)) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    // The off hand takes anything, as a player's does; armour only where it is worn.
                    return worn == EquipmentSlot.OFFHAND || viewer.getEquipmentSlotForItem(stack) == worn;
                }

                @Override
                public int getMaxStackSize() {
                    return worn == EquipmentSlot.OFFHAND ? super.getMaxStackSize() : 1;
                }

                @Override
                public com.mojang.datafixers.util.Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
                    return com.mojang.datafixers.util.Pair.of(InventoryMenu.BLOCK_ATLAS, empty);
                }
            });
        }
        // Her pack as a player's: three rows of the main inventory, then the hotbar; where a chest of four
        // rows draws them (the rows touch), then the player's as that chest places them.
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(pack, 9 + row * 9 + column, 8 + column * 18, 18 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(pack, column, 8 + column * 18, 72));
        }
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(player, 9 + row * 9 + column, 8 + column * 18, 103 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(player, column, 8 + column * 18, 161));
        }
    }

    /** The menu slot showing this equipment slot of hers. */
    public int armourSlot(EquipmentSlot worn) {
        return NpcEquipment.indexOf(worn);
    }

    /** The menu slot showing this slot of her pack (0 to 8 her hotbar). */
    public int packSlot(int slot) {
        return slot < 9 ? EQUIPMENT + 27 + slot : EQUIPMENT + slot - 9;
    }

    /** The menu slot showing this slot of the player's inventory (0 to 8 their hotbar). */
    public int playerSlot(int slot) {
        return slot < 9 ? HERS + 27 + slot : HERS + slot - 9;
    }

    /** Shift-click: from her to the player; from the player, armour onto her, the rest into her pack. */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (index < HERS) {
            if (!moveItemStackTo(stack, HERS, HERS + PLAYERS, true)) {
                return ItemStack.EMPTY;
            }
        } else {
            EquipmentSlot worn = player.getEquipmentSlotForItem(stack);
            int armour = worn.getType() == EquipmentSlot.Type.HUMANOID_ARMOR ? armourSlot(worn) : -1;
            boolean intoArmour = armour >= 0 && !slots.get(armour).hasItem()
                    && moveItemStackTo(stack, armour, armour + 1, false);
            if (!intoArmour && !moveItemStackTo(stack, EQUIPMENT, HERS, false)) {
                return ItemStack.EMPTY;
            }
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return before;
    }

    @Override
    public boolean stillValid(Player player) {
        return npc != null && npc.isAlive() && !npc.isRemoved() && player.level() == npc.level()
                && player.distanceToSqr(npc) <= NEAR_SQUARED && allowed.test(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (hers) {
            npc.inventoryClosed();
        }
    }
}
