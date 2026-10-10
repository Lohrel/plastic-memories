package dev.lohrel.plasticmemories.entity;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.home.HomeDeedItem;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registers our NPC, its attributes and its spawn egg. */
public final class NpcEntities {
    private static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, PlasticMemories.MOD_ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, PlasticMemories.MOD_ID);

    /** Player-sized, so a player's skin, doors and paths all fit it. */
    public static final DeferredHolder<EntityType<?>, EntityType<PlasticNpc>> NPC = ENTITY_TYPES.register("npc",
            () -> EntityType.Builder.<PlasticNpc>of(PlasticNpc::new, MobCategory.MISC)
                    .sized(0.6f, 1.8f)
                    .eyeHeight(1.62f)
                    .clientTrackingRange(10)
                    .build(PlasticMemories.MOD_ID + ":npc"));

    /**
     * Her fishing hook (ADR 027 §1), the game's own bobber's size. Never saved: a hook outlives no cast.
     * Its place is sent every tick, as clients draw it where the server says rather than work it out.
     */
    public static final DeferredHolder<EntityType<?>, EntityType<NpcFishingHook>> FISHING_HOOK =
            ENTITY_TYPES.register("fishing_hook", () -> EntityType.Builder.<NpcFishingHook>of(NpcFishingHook::new,
                            MobCategory.MISC)
                    .noSave()
                    .noSummon()
                    .sized(0.25f, 0.25f)
                    .clientTrackingRange(4)
                    .updateInterval(1)
                    .build(PlasticMemories.MOD_ID + ":fishing_hook"));

    public static final DeferredHolder<Item, DeferredSpawnEggItem> NPC_SPAWN_EGG = ITEMS.register("npc_spawn_egg",
            () -> new NpcSpawnEggItem(NPC, 0x6a8caf, 0xe8d3a8, new Item.Properties()));

    /** Marks a home and its areas, and who lives there (ADR 021). */
    public static final DeferredHolder<Item, HomeDeedItem> HOME_DEED = ITEMS.register("home_deed",
            () -> new HomeDeedItem(new Item.Properties()));

    private NpcEntities() {
    }

    public static void register(IEventBus modBus) {
        ENTITY_TYPES.register(modBus);
        ITEMS.register(modBus);
        dev.lohrel.plasticmemories.npc.NpcAttachments.register(modBus);
        dev.lohrel.plasticmemories.inventory.NpcMenus.register(modBus);
        modBus.addListener(NpcEntities::attributes);
        modBus.addListener(NpcEntities::creativeTab);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        event.put(NPC.get(), PlasticNpc.attributes().build());
    }

    private static void creativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            event.accept(NPC_SPAWN_EGG.get());
        }
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(HOME_DEED.get());
        }
    }
}
