package dev.lohrel.plasticmemories.client.entity;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.client.parts.DrawnParts;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Client-only, between frames: takes in drawn parts the server sent, and frees NPC skin textures,
 * never while one may still be drawn.
 */
@EventBusSubscriber(modid = PlasticMemories.MOD_ID, value = Dist.CLIENT)
public final class NpcSkinTicker {
    private NpcSkinTicker() {
    }

    @SubscribeEvent
    static void afterTick(ClientTickEvent.Post event) {
        DrawnParts.takeDelivered();
        NpcSkins.releaseRetired();
    }
}
