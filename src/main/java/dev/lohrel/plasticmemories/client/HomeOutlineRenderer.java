package dev.lohrel.plasticmemories.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.home.HomeBox;
import dev.lohrel.plasticmemories.home.HomeDeedItem;
import dev.lohrel.plasticmemories.home.HomeMarking;
import dev.lohrel.plasticmemories.home.HomeOutlines;
import dev.lohrel.plasticmemories.network.HomeOutlinesInbox;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * While the Home Deed is held: the homes the server sent drawn as translucent boxes, the home blue and each
 * area its own colour, and the box being marked previewed from its first corner to the block looked at.
 */
@EventBusSubscriber(modid = PlasticMemories.MOD_ID, value = Dist.CLIENT)
public final class HomeOutlineRenderer {
    /** The server sends once a second; past three seconds the deed was put away or the server went quiet. */
    private static final long FRESH_NANOS = 3_000_000_000L;
    private static final float FILL_ALPHA = 0.12f;
    private static final float[] HOME = {0.25f, 0.55f, 1.0f};
    private static final float[] PREVIEW = {1.0f, 1.0f, 1.0f};
    private static final float[] KITCHEN = {1.0f, 0.6f, 0.15f};
    private static final float[] STORAGE = {1.0f, 0.9f, 0.2f};
    private static final float[] BEDROOM = {0.75f, 0.4f, 1.0f};
    private static final float[] BATHROOM = {0.2f, 0.9f, 0.9f};
    /** The shower: a brighter blue than its bathroom, so the spot stands out inside it. */
    private static final float[] SHOWER = {0.3f, 0.6f, 1.0f};
    /**
     * As the game's debug box, but writing no depth and drawing both sides: the home's faces would
     * otherwise hide the areas inside it, and a box stood in would show no fill.
     */
    private static final RenderType FILL = RenderType.create("plastic_memories_home_fill",
            DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.TRIANGLE_STRIP, 1536, false, true,
            RenderType.CompositeState.builder()
                    .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                    .setLayeringState(RenderStateShard.VIEW_OFFSET_Z_LAYERING)
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setCullState(RenderStateShard.NO_CULL)
                    .createCompositeState(false));

    private HomeOutlineRenderer() {
    }

    private record Drawn(AABB box, float[] colour) {
    }

    @SubscribeEvent
    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            return;
        }
        ItemStack deed = held(player);
        if (deed.isEmpty()) {
            return;
        }
        List<Drawn> boxes = new ArrayList<>();
        String dimension = minecraft.level.dimension().location().toString();
        for (HomeOutlines.Outline outline : HomeOutlinesInbox.fresh(dimension, System.nanoTime(), FRESH_NANOS)) {
            // The home a hair outside its blocks and each area a hair inside, so their faces never fight.
            boxes.add(new Drawn(aabb(outline.bounds()).inflate(0.01), HOME));
            outline.areas().forEach((area, parts) -> parts.forEach(part ->
                    boxes.add(new Drawn(aabb(part).deflate(0.02), colour(area)))));
            // Where she showers (ADR 034 §3): the column she stands in, two blocks tall.
            outline.shower().ifPresent(spot -> boxes.add(new Drawn(new AABB(spot.getX() + 0.2, spot.getY(),
                    spot.getZ() + 0.2, spot.getX() + 0.8, spot.getY() + 2, spot.getZ() + 0.8), SHOWER)));
        }
        preview(minecraft, deed, dimension).ifPresent(boxes::add);
        if (boxes.isEmpty()) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        VertexConsumer fill = buffers.getBuffer(FILL);
        for (Drawn drawn : boxes) {
            AABB box = drawn.box();
            LevelRenderer.addChainedFilledBoxVertices(pose, fill, box.minX, box.minY, box.minZ, box.maxX, box.maxY,
                    box.maxZ, drawn.colour()[0], drawn.colour()[1], drawn.colour()[2], FILL_ALPHA);
        }
        buffers.endBatch(FILL);
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        for (Drawn drawn : boxes) {
            LevelRenderer.renderLineBox(pose, lines, drawn.box(), drawn.colour()[0], drawn.colour()[1],
                    drawn.colour()[2], 0.9f);
        }
        buffers.endBatch(RenderType.lines());
        pose.popPose();
    }

    @SubscribeEvent
    static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        HomeOutlinesInbox.clear();
    }

    private static ItemStack held(LocalPlayer player) {
        if (player.getMainHandItem().is(NpcEntities.HOME_DEED.get())) {
            return player.getMainHandItem();
        }
        return player.getOffhandItem().is(NpcEntities.HOME_DEED.get()) ? player.getOffhandItem() : ItemStack.EMPTY;
    }

    /** From the first corner clicked to the block looked at: a box one block tall shows before it is made. */
    private static Optional<Drawn> preview(Minecraft minecraft, ItemStack deed, String dimension) {
        if (!(minecraft.hitResult instanceof BlockHitResult looked) || looked.getType() != HitResult.Type.BLOCK) {
            return Optional.empty();
        }
        HomeMarking.State state = HomeDeedItem.state(deed);
        Optional<BlockPos> corner = state.cornerDimension().equals(Optional.of(dimension)) ? state.corner()
                : Optional.empty();
        if (corner.isEmpty()) {
            return Optional.empty();
        }
        // A new home has no colour yet; one being moved is drawn blue, as it will be.
        float[] colour = state.target().area().map(HomeOutlineRenderer::colour)
                .orElse(state.homeId().isPresent() ? HOME : PREVIEW);
        return Optional.of(new Drawn(aabb(HomeBox.of(corner.get(), looked.getBlockPos())).inflate(0.02), colour));
    }

    private static AABB aabb(HomeBox box) {
        return new AABB(box.min().getX(), box.min().getY(), box.min().getZ(),
                box.max().getX() + 1, box.max().getY() + 1, box.max().getZ() + 1);
    }

    private static float[] colour(HomeArea area) {
        return switch (area) {
            case KITCHEN -> KITCHEN;
            case STORAGE -> STORAGE;
            case BEDROOM -> BEDROOM;
            case BATHROOM -> BATHROOM;
        };
    }
}
