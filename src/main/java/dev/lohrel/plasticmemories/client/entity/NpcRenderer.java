package dev.lohrel.plasticmemories.client.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Draws our NPC with its GeckoLib model and animations. */
public final class NpcRenderer extends GeoEntityRenderer<PlasticNpc> {
    public NpcRenderer(EntityRendererProvider.Context context) {
        super(context, new NpcModel());
        // The model is two blocks tall at GeckoLib's 16 pixels a block; this makes it exactly the
        // 1.8-block hitbox, a hair shorter than the game draws players, so it never towers over one.
        withScale(0.9f);
        shadowRadius = 0.5f;
        addRenderLayer(new HeldItemLayer(this));
        addRenderLayer(new NpcArmourLayer(this));
    }

    /** Height and build (ADR 017), on top of the fixed scale above; the hitbox follows on the entity. */
    @Override
    public void preRender(PoseStack poseStack, PlasticNpc npc, BakedGeoModel model, MultiBufferSource bufferSource,
                          VertexConsumer buffer, boolean isReRender, float partialTick, int packedLight,
                          int packedOverlay, int colour) {
        if (!isReRender) {
            NpcAppearance look = npc.appearance();
            poseStack.scale(look.build(), look.height(), look.build());
        }
        super.preRender(poseStack, npc, model, bufferSource, buffer, isReRender, partialTick, packedLight,
                packedOverlay, colour);
    }
}
