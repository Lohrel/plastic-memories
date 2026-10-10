package dev.lohrel.plasticmemories.client.entity;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;

/** Client-only: tells the game how to draw our NPC. */
@EventBusSubscriber(modid = PlasticMemories.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NpcRendering {
    private NpcRendering() {
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(NpcEntities.NPC.get(), NpcRenderer::new);
        event.registerEntityRenderer(NpcEntities.FISHING_HOOK.get(), NpcFishingHookRenderer::new);
    }

    /** A resource pack can replace parts: stacked skins are rebuilt from the new files (F3+T too). */
    @SubscribeEvent
    static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) manager -> NpcSkins.forgetAll());
    }
}
