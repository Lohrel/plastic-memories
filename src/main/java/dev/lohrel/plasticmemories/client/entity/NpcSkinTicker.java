package dev.lohrel.plasticmemories.client.entity;

import dev.lohrel.plasticmemories.PlasticMemories;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Client-only: frees NPC skin textures between frames, never while one may still be drawn. */
@EventBusSubscriber(modid = PlasticMemories.MOD_ID, value = Dist.CLIENT)
public final class NpcSkinTicker {
    private NpcSkinTicker() {
    }

    @SubscribeEvent
    static void afterTick(ClientTickEvent.Post event) {
        NpcSkins.releaseRetired();
    }
}
