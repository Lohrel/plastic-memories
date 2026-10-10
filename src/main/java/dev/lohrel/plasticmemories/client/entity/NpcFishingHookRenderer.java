package dev.lohrel.plasticmemories.client.entity;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.lohrel.plasticmemories.entity.NpcFishingHook;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Her fishing hook (ADR 027 §1), drawn as the game draws its own: the bobber facing the camera and the
 * line sagging to the hand that holds the rod, hers, worked out as the game works out a player's seen
 * from outside. To see in play: game tests run no client.
 */
final class NpcFishingHookRenderer extends EntityRenderer<NpcFishingHook> {
    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/fishing_hook.png");
    private static final RenderType RENDER_TYPE = RenderType.entityCutout(TEXTURE);
    private static final int LINE_SEGMENTS = 16;

    NpcFishingHookRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(NpcFishingHook hook, float yaw, float partialTicks, PoseStack poseStack, MultiBufferSource buffer,
                       int packedLight) {
        if (!(hook.angler() instanceof LivingEntity angler)) {
            return;
        }
        poseStack.pushPose();
        poseStack.pushPose();
        poseStack.scale(0.5f, 0.5f, 0.5f);
        poseStack.mulPose(entityRenderDispatcher.cameraOrientation());
        PoseStack.Pose bobber = poseStack.last();
        VertexConsumer quad = buffer.getBuffer(RENDER_TYPE);
        vertex(quad, bobber, packedLight, 0.0f, 0, 0, 1);
        vertex(quad, bobber, packedLight, 1.0f, 0, 1, 1);
        vertex(quad, bobber, packedLight, 1.0f, 1, 1, 0);
        vertex(quad, bobber, packedLight, 0.0f, 1, 0, 0);
        poseStack.popPose();
        Vec3 hand = handOf(angler, partialTicks);
        Vec3 end = hook.getPosition(partialTicks).add(0.0, 0.25, 0.0);
        float dx = (float) (hand.x - end.x);
        float dy = (float) (hand.y - end.y);
        float dz = (float) (hand.z - end.z);
        VertexConsumer line = buffer.getBuffer(RenderType.lineStrip());
        PoseStack.Pose pose = poseStack.last();
        for (int segment = 0; segment <= LINE_SEGMENTS; segment++) {
            stringVertex(dx, dy, dz, line, pose, (float) segment / LINE_SEGMENTS, (float) (segment + 1) / LINE_SEGMENTS);
        }
        poseStack.popPose();
        super.render(hook, yaw, partialTicks, poseStack, buffer, packedLight);
    }

    /** Her rod hand, as the game places a player's seen from outside (FishingHookRenderer). */
    private static Vec3 handOf(LivingEntity angler, float partialTicks) {
        int side = angler.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        float body = Mth.lerp(partialTicks, angler.yBodyRotO, angler.yBodyRot) * Mth.DEG_TO_RAD;
        double sin = Mth.sin(body);
        double cos = Mth.cos(body);
        float scale = angler.getScale();
        double across = side * 0.35 * scale;
        double ahead = 0.8 * scale;
        float crouch = angler.isCrouching() ? -0.1875f : 0.0f;
        return angler.getEyePosition(partialTicks).add(-cos * across - sin * ahead, crouch - 0.45 * scale,
                -sin * across + cos * ahead);
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, int packedLight, float x, int y, int u, int v) {
        consumer.addVertex(pose, x - 0.5f, y - 0.5f, 0.0f)
                .setColor(-1)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(packedLight)
                .setNormal(pose, 0.0f, 1.0f, 0.0f);
    }

    /** One stretch of the line, sagging as the game's does. */
    private static void stringVertex(float x, float y, float z, VertexConsumer consumer, PoseStack.Pose pose,
                                     float fraction, float nextFraction) {
        float startX = x * fraction;
        float startY = y * (fraction * fraction + fraction) * 0.5f + 0.25f;
        float startZ = z * fraction;
        float stepX = x * nextFraction - startX;
        float stepY = y * (nextFraction * nextFraction + nextFraction) * 0.5f + 0.25f - startY;
        float stepZ = z * nextFraction - startZ;
        float length = Mth.sqrt(stepX * stepX + stepY * stepY + stepZ * stepZ);
        consumer.addVertex(pose, startX, startY, startZ).setColor(-16777216)
                .setNormal(pose, stepX / length, stepY / length, stepZ / length);
    }

    @Override
    public ResourceLocation getTextureLocation(NpcFishingHook hook) {
        return TEXTURE;
    }
}
