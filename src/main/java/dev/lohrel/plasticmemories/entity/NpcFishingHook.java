package dev.lohrel.plasticmemories.entity;

import javax.annotation.Nullable;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.server.level.ServerEntity;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Her fishing hook (ADR 027 §1): the game's own, cast and reeled in by her hands (a player of her own),
 * so the bite, the catch and its luck are the game's, Lure and Luck of the Sea included. Only what
 * clients are told differs: the game's hook needs its owner to be a player they know, which her hands
 * are not, so they are told who holds the rod instead, and draw the line to her hand.
 */
public final class NpcFishingHook extends FishingHook {
    /** Who holds the rod, by entity id: the line runs to her hand. */
    private int angler = -1;

    /** A client's copy, made from what the server sends. */
    public NpcFishingHook(EntityType<? extends NpcFishingHook> type, Level level) {
        super(type, level);
    }

    /** Cast by her hands, standing where she stands, looking where she aims, as FishingHook(Player, ...) is. */
    public NpcFishingHook(Player hands, LivingEntity angler, Level level, int luck, int lureSpeed) {
        super(NpcEntities.FISHING_HOOK.get(), level, luck, lureSpeed);
        this.angler = angler.getId();
        setOwner(hands);
        float pitch = hands.getXRot();
        float yaw = hands.getYRot();
        float cosYaw = Mth.cos(-yaw * Mth.DEG_TO_RAD - Mth.PI);
        float sinYaw = Mth.sin(-yaw * Mth.DEG_TO_RAD - Mth.PI);
        float cosPitch = -Mth.cos(-pitch * Mth.DEG_TO_RAD);
        float sinPitch = Mth.sin(-pitch * Mth.DEG_TO_RAD);
        moveTo(hands.getX() - sinYaw * 0.3, hands.getEyeY(), hands.getZ() - cosYaw * 0.3, yaw, pitch);
        Vec3 throwing = new Vec3(-sinYaw, Mth.clamp(-(sinPitch / cosPitch), -5.0f, 5.0f), -cosYaw);
        double length = throwing.length();
        throwing = throwing.multiply(0.6 / length + random.triangle(0.5, 0.0103365),
                0.6 / length + random.triangle(0.5, 0.0103365), 0.6 / length + random.triangle(0.5, 0.0103365));
        setDeltaMovement(throwing);
        setYRot((float) (Mth.atan2(throwing.x, throwing.z) * Mth.RAD_TO_DEG));
        setXRot((float) (Mth.atan2(throwing.y, throwing.horizontalDistance()) * Mth.RAD_TO_DEG));
        yRotO = getYRot();
        xRotO = getXRot();
    }

    /** Who holds the rod, where clients can see her; null if not here. */
    @Nullable
    public Entity angler() {
        return level().getEntity(angler);
    }

    /** Clients are told who holds the rod, not her hands, whom they cannot see. */
    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket(ServerEntity entity) {
        return new ClientboundAddEntityPacket(this, entity, angler);
    }

    /**
     * As any entity is made from the packet, the rod's holder kept for the line. Not the game's hook's
     * way, which drops a hook whose owner is not a player, with an error in every client's log.
     */
    @Override
    public void recreateFromPacket(ClientboundAddEntityPacket packet) {
        double x = packet.getX();
        double y = packet.getY();
        double z = packet.getZ();
        syncPacketPositionCodec(x, y, z);
        moveTo(x, y, z);
        setXRot(packet.getXRot());
        setYRot(packet.getYRot());
        setId(packet.getId());
        setUUID(packet.getUUID());
        angler = packet.getData();
    }

    /**
     * The server runs the game's hook; a client only shows it where the server says it is (its type
     * sends that every tick), as the game's hook would drop itself there for want of a player owner.
     */
    @Override
    public void tick() {
        if (level().isClientSide()) {
            baseTick();
            return;
        }
        super.tick();
    }
}
