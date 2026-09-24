package dev.lohrel.plasticmemories.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * What a player is looking at, worked out on the server from where they stand and face: a creature,
 * or a point on a block, or a point far off in the sky.
 */
record PlayerSight(Entity entity, Vec3 point) {
    /** Far enough to point out a mountain, near enough that it is still something in particular. */
    static final double REACH = 64.0;

    /** Where to look: a creature's eyes follow it as it moves; anything else stays put. */
    Vec3 position() {
        return entity != null && entity.isAlive() ? entity.getEyePosition() : point;
    }

    /** @param ignored the NPC being spoken to, who is never the thing being pointed at */
    static PlayerSight of(ServerPlayer player, Entity ignored) {
        Vec3 eye = player.getEyePosition();
        Vec3 view = player.getViewVector(1.0f);
        HitResult block = player.pick(REACH, 1.0f, true);
        double reach = block.getType() == HitResult.Type.MISS ? REACH : block.getLocation().distanceTo(eye);
        Vec3 end = eye.add(view.scale(reach));
        AABB swept = player.getBoundingBox().expandTowards(view.scale(reach)).inflate(1.0);
        EntityHitResult creature = ProjectileUtil.getEntityHitResult(player, eye, end, swept,
                entity -> entity != ignored && !entity.isSpectator() && entity.isPickable(), reach * reach);
        if (creature != null) {
            return new PlayerSight(creature.getEntity(), creature.getLocation());
        }
        return new PlayerSight(null, block.getType() == HitResult.Type.MISS ? end : block.getLocation());
    }
}
