package dev.lohrel.plasticmemories.client.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.lohrel.plasticmemories.entity.PlasticNpc;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.BlockAndItemGeoLayer;

/** Draws what the NPC holds at the ends of its arms, turned the way a player holds things. */
final class HeldItemLayer extends BlockAndItemGeoLayer<PlasticNpc> {
    HeldItemLayer(GeoRenderer<PlasticNpc> renderer) {
        super(renderer);
    }

    @Override
    protected ItemStack getStackForBone(GeoBone bone, PlasticNpc npc) {
        return switch (bone.getName()) {
            // Only the main hand: tasks never fill the off hand, and GeckoLib's layer would draw a
            // left-hand item unmirrored. Add it with a mirrored render if a task ever needs it.
            case "right_hand" -> npc.getMainHandItem();
            default -> null;
        };
    }

    @Override
    protected ItemDisplayContext getTransformTypeForStack(GeoBone bone, ItemStack stack, PlasticNpc npc) {
        return ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
    }

    @Override
    protected void renderStackForBone(PoseStack poseStack, GeoBone bone, ItemStack stack, PlasticNpc npc,
                                      MultiBufferSource bufferSource, float partialTick, int packedLight,
                                      int packedOverlay) {
        // The same turn the vanilla player's item layer gives a held item: out of the fist, pointing forward.
        poseStack.mulPose(Axis.XP.rotationDegrees(-90.0f));
        super.renderStackForBone(poseStack, bone, stack, npc, bufferSource, partialTick, packedLight, packedOverlay);
    }
}
