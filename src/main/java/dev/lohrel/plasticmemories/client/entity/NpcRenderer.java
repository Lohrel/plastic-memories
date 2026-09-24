package dev.lohrel.plasticmemories.client.entity;

import dev.lohrel.plasticmemories.entity.PlasticNpc;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Draws our NPC with its GeckoLib model and animations. */
public final class NpcRenderer extends GeoEntityRenderer<PlasticNpc> {
    public NpcRenderer(EntityRendererProvider.Context context) {
        super(context, new NpcModel());
        // The model is two blocks tall at GeckoLib's 16 pixels a block; the game draws players at
        // this scale, which is what makes a 1.8-block hitbox and a player's eye height fit.
        withScale(0.9375f);
        shadowRadius = 0.5f;
    }
}
