package dev.lohrel.plasticmemories.inventory;

import dev.lohrel.plasticmemories.PlasticMemories;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The NPC's own screens. */
public final class NpcMenus {
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, PlasticMemories.MOD_ID);

    /** Her inventory; the client is told only which entity it is (ADR 027 §1). */
    public static final Supplier<MenuType<NpcInventoryMenu>> NPC_INVENTORY = MENUS.register("npc_inventory",
            () -> IMenuTypeExtension.create(NpcInventoryMenu::client));

    private NpcMenus() {
    }

    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
    }
}
