package dev.lohrel.plasticmemories.server;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Where "wait there" means: the spot the player is looking at.
 *
 * <p>Worked out on the server from the player's own position and facing, which the server already
 * knows, so a client cannot send an NPC anywhere it could not have pointed at. "Wait here" said
 * while looking at the NPC means where they stand, and so does looking at the sky.
 *
 * <p>Only somewhere the NPC would stand of its own accord counts. Pointing at a lava lake is not a
 * way to get rid of someone.
 */
final class WaitSpot {
    /** Further than this is not "there", it is the horizon. */
    private static final double REACH = 32.0;
    /** About ten degrees: looking at the NPC rather than past them. */
    private static final double LOOKING_AT_COSINE = 0.985;
    /** How far down to look for ground under a spot on the side of a wall. */
    private static final int MAX_DROP = 4;

    private WaitSpot() {
    }

    /** The spot to wait at, or empty for "right where you are". */
    static Optional<BlockPos> lookedAt(ServerPlayer player, Mob npc) {
        Vec3 eye = player.getEyePosition();
        Vec3 view = player.getViewVector(1.0f);
        Vec3 toNpc = npc.getBoundingBox().getCenter().subtract(eye);
        if (toNpc.lengthSqr() > 1.0e-6 && toNpc.normalize().dot(view) >= LOOKING_AT_COSINE) {
            return Optional.empty();
        }
        // Fluids stop the ray: looking at a pond means the pond, not the floor under it.
        HitResult hit = player.pick(REACH, 1.0f, true);
        if (hit.getType() != HitResult.Type.BLOCK || !(hit instanceof BlockHitResult block)) {
            return Optional.empty();
        }
        BlockPos spot = block.getDirection() == Direction.UP
                ? block.getBlockPos().above()
                : block.getBlockPos().relative(block.getDirection());
        return ground(player.serverLevel(), spot).filter(ground -> safeToStand(npc, ground));
    }

    /**
     * Whether the NPC's own pathfinding would happily stand here: not in fluid, fire, a cobweb or a
     * berry bush, and not beside one. It is the same judgement the villager makes for every step of
     * a walk, so a spot it accepts is one it would have walked to anyway.
     */
    static boolean safeToStand(Mob npc, BlockPos feet) {
        return npc.getPathfindingMalus(WalkNodeEvaluator.getPathTypeStatic(npc, feet)) == 0.0f;
    }

    /** Settles a spot onto the floor beneath it, if there is floor near enough to stand on. */
    private static Optional<BlockPos> ground(ServerLevel level, BlockPos spot) {
        BlockPos current = spot;
        for (int drop = 0; drop <= MAX_DROP; drop++) {
            if (!roomFor(level, current)) {
                return Optional.empty();
            }
            if (level.getBlockState(current.below()).isFaceSturdy(level, current.below(), Direction.UP)) {
                return Optional.of(current);
            }
            current = current.below();
        }
        return Optional.empty();
    }

    /** Two blocks of air, or of anything a person can stand in, like grass or an open door. */
    private static boolean roomFor(ServerLevel level, BlockPos feet) {
        return level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty();
    }
}
