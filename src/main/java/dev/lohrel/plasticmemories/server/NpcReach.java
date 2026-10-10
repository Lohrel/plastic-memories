package dev.lohrel.plasticmemories.server;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * A player's reach (ADR 027 §1): she works a block within a survival player's reach of her eyes, and
 * only one she sees, never through a wall, nor through leaves, which stop a player's aim as well.
 */
final class NpcReach {
    static final double BLOCKS = Player.DEFAULT_BLOCK_INTERACTION_RANGE;

    private NpcReach() {
    }

    /** Within reach of these eyes: measured to the nearest point of the block, as the game measures a player's. */
    static boolean reaches(Vec3 eyes, BlockPos block) {
        return new AABB(block).distanceToSqr(eyes) <= BLOCKS * BLOCKS;
    }

    /** As a player aims: the line from the eyes to the block's middle meets that block before any other. */
    static boolean sees(Level level, Vec3 eyes, BlockPos block, Entity viewer) {
        BlockHitResult hit = level.clip(new ClipContext(eyes, Vec3.atCenterOf(block), ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, viewer));
        return hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(block);
    }

    /** Whether she can work the block from where she stands now. */
    static boolean canWork(Mob body, BlockPos block) {
        Vec3 eyes = body.getEyePosition();
        return reaches(eyes, block) && sees(body.level(), eyes, block, body);
    }

    /** Her eyes, were she standing on this block. */
    static Vec3 eyesAt(Mob body, BlockPos standing) {
        return Vec3.atBottomCenterOf(standing).add(0, body.getEyeHeight(), 0);
    }
}
