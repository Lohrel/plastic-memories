package dev.lohrel.plasticmemories.client.entity;

import dev.lohrel.plasticmemories.entity.PlasticNpc;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.SkullModelBase;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.SkullBlockRenderer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.SkullBlock;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoRenderer;
import software.bernie.geckolib.renderer.layer.ItemArmorGeoLayer;
import software.bernie.geckolib.util.RenderUtil;

/** What she wears, drawn on her as on a player (ADR 027 §1): the game's own armour models on her bones. */
final class NpcArmourLayer extends ItemArmorGeoLayer<PlasticNpc> {
    /** The heads that can be worn, made once: a reload makes a new renderer, and with it a new layer. */
    private Map<SkullBlock.Type, SkullModelBase> skulls;

    NpcArmourLayer(GeoRenderer<PlasticNpc> renderer) {
        super(renderer);
    }

    @Override
    protected ItemStack getArmorItemForBone(GeoBone bone, PlasticNpc npc) {
        return switch (bone.getName()) {
            case "head" -> helmetStack;
            case "body", "right_arm", "left_arm" -> chestplateStack;
            // The waist is the leggings' band over her body, as on a player.
            case "waist", "right_leg", "left_leg" -> leggingsStack;
            // Boots have bones of their own, so they show with leggings over the same leg.
            case "right_boot", "left_boot" -> bootsStack;
            default -> null;
        };
    }

    @Override
    protected EquipmentSlot getEquipmentSlotForBone(GeoBone bone, ItemStack stack, PlasticNpc npc) {
        return switch (bone.getName()) {
            case "head" -> EquipmentSlot.HEAD;
            case "waist", "right_leg", "left_leg" -> EquipmentSlot.LEGS;
            case "right_boot", "left_boot" -> EquipmentSlot.FEET;
            default -> EquipmentSlot.CHEST;
        };
    }

    /**
     * GeckoLib sizes a piece by its bone's first cube: a boot or waist bone has none, so it is sized and
     * placed as the leg or body it hangs from (same pivot). And GeckoLib has already turned the pose with
     * the bone, so the part is not turned again, or the armour would swing twice as far as the limb under it.
     */
    @Override
    protected void prepModelPartForRender(PoseStack poseStack, GeoBone bone, ModelPart sourcePart) {
        GeoBone sized = bone.getCubes().isEmpty() && bone.getParent() != null ? bone.getParent() : bone;
        super.prepModelPartForRender(poseStack, sized, sourcePart);
        sourcePart.xRot = 0;
        sourcePart.yRot = 0;
        sourcePart.zRot = 0;
    }

    /** A worn head, drawn as GeckoLib does but, for the same reason, set on her neck without turning it again. */
    @Override
    protected void renderSkullAsArmor(PoseStack poseStack, GeoBone bone, ItemStack stack, AbstractSkullBlock skullBlock,
                                      MultiBufferSource bufferSource, int packedLight) {
        if (skulls == null) {
            skulls = SkullBlockRenderer.createSkullRenderers(Minecraft.getInstance().getEntityModels());
        }
        SkullBlock.Type type = skullBlock.getType();
        poseStack.pushPose();
        RenderUtil.translateToPivotPoint(poseStack, bone);
        poseStack.scale(1.1875f, 1.1875f, 1.1875f);
        poseStack.translate(-0.5f, 0.0f, -0.5f);
        SkullBlockRenderer.renderSkull(null, 0.0f, 0.0f, poseStack, bufferSource, packedLight, skulls.get(type),
                SkullBlockRenderer.getRenderType(type, stack.get(DataComponents.PROFILE)));
        poseStack.popPose();
    }

    @Override
    protected ModelPart getModelPartForBone(GeoBone bone, EquipmentSlot slot, ItemStack stack, PlasticNpc npc,
                                            HumanoidModel<?> baseModel) {
        return switch (bone.getName()) {
            case "head" -> baseModel.head;
            case "right_arm" -> baseModel.rightArm;
            case "left_arm" -> baseModel.leftArm;
            case "right_leg", "right_boot" -> baseModel.rightLeg;
            case "left_leg", "left_boot" -> baseModel.leftLeg;
            default -> baseModel.body;
        };
    }
}
