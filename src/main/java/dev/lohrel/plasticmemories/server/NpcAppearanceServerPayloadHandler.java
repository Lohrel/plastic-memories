package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.network.NpcAppearanceRequestPayload;
import dev.lohrel.plasticmemories.network.NpcAppearanceSnapshotPayload;
import dev.lohrel.plasticmemories.network.NpcAppearanceUpdatePayload;
import dev.lohrel.plasticmemories.network.NpcProfileResultCode;
import dev.lohrel.plasticmemories.npc.AppearanceParts;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.NpcNames;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Serves and changes how one of our NPCs looks (ADR 017). Anyone nearby may look; operators, the host
 * and the NPC's owner may change it. The appearance itself was clamped and filtered as it was read.
 */
public final class NpcAppearanceServerPayloadHandler {
    /** A second between saves: each one is sent to every player who can see the NPC. */
    static final long SAVE_COOLDOWN_TICKS = 20;
    static final PlayerRequestLimiter LOOKS = new PlayerRequestLimiter(1);
    static final PlayerRequestLimiter SAVES = new PlayerRequestLimiter(SAVE_COOLDOWN_TICKS);

    private NpcAppearanceServerPayloadHandler() {
    }

    public static void handleRequest(NpcAppearanceRequestPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        NpcProfileResultCode admission = admit(LOOKS, player, payload.requestId());
        if (admission != NpcProfileResultCode.SUCCESS) {
            respond(player, payload.npcId(), payload.requestId(), admission, NpcAppearance.DEFAULT, false);
            return;
        }
        PlasticNpc npc = ours(player.serverLevel().getEntity(payload.npcId()));
        boolean mayDress = npc != null && canDress(player, npc) && !npc.appearanceReadOnly();
        NpcProfileResultCode verdict = vet(npc != null, distanceSquared(player, npc), mayDress, false);
        respond(player, payload.npcId(), payload.requestId(), verdict,
                verdict == NpcProfileResultCode.SUCCESS ? npc.appearance() : NpcAppearance.DEFAULT, mayDress);
    }

    public static void handleUpdate(NpcAppearanceUpdatePayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        NpcProfileResultCode admission = admit(SAVES, player, payload.requestId());
        if (admission != NpcProfileResultCode.SUCCESS) {
            respond(player, payload.npcId(), payload.requestId(), admission, NpcAppearance.DEFAULT, false);
            return;
        }
        PlasticNpc npc = ours(player.serverLevel().getEntity(payload.npcId()));
        boolean mayDress = npc != null && canDress(player, npc);
        NpcProfileResultCode verdict = vet(npc != null, distanceSquared(player, npc), mayDress, true);
        if (verdict != NpcProfileResultCode.SUCCESS) {
            respond(player, payload.npcId(), payload.requestId(), verdict, NpcAppearance.DEFAULT, mayDress);
            return;
        }
        var store = NpcPartsSavedData.get(player.serverLevel()).store();
        if (firstMissing(payload.appearance(), store::has).isPresent()) {
            respond(player, payload.npcId(), payload.requestId(), NpcProfileResultCode.MISSING_PART,
                    NpcAppearance.DEFAULT, true);
            return;
        }
        if (!npc.setAppearance(payload.appearance())) {
            respond(player, payload.npcId(), payload.requestId(), NpcProfileResultCode.STORAGE_READ_ONLY,
                    npc.appearance(), false);
            return;
        }
        // Not a name (blank, too long, formatting codes): she keeps the one she has.
        NpcNames.clean(payload.name()).ifPresent(name -> npc.setCustomName(Component.literal(name)));
        respond(player, payload.npcId(), payload.requestId(), NpcProfileResultCode.SUCCESS, npc.appearance(), true);
    }

    static void forgetPlayer(UUID playerId) {
        LOOKS.forget(playerId);
        SAVES.forget(playerId);
    }

    static void reset() {
        LOOKS.clear();
        SAVES.clear();
    }

    /**
     * The checks after admission, in the order they are answered: an NPC that is not ours or not
     * there, then one out of reach, then, only for a change, whether this player may dress it.
     */
    static NpcProfileResultCode vet(boolean found, double distanceSquared, boolean mayDress, boolean changing) {
        if (!found) {
            return NpcProfileResultCode.INVALID_NPC;
        }
        if (distanceSquared > ServerNpcs.INTERACTION_RANGE_SQUARED) {
            return NpcProfileResultCode.OUT_OF_RANGE;
        }
        return changing && !mayDress ? NpcProfileResultCode.PERMISSION_DENIED : NpcProfileResultCode.SUCCESS;
    }

    /** The first drawn part the look uses that the world does not have, if any (ADR 018). */
    static Optional<String> firstMissing(NpcAppearance look, Predicate<String> stored) {
        return AppearanceParts.drawn(look).stream().filter(stored.negate()).findFirst();
    }

    private static NpcProfileResultCode admit(PlayerRequestLimiter limiter, ServerPlayer player, long requestId) {
        if (requestId <= 0) {
            return NpcProfileResultCode.INVALID_REQUEST;
        }
        return switch (limiter.admit(player.getUUID(), requestId, player.serverLevel().getGameTime())) {
            case ACCEPTED -> NpcProfileResultCode.SUCCESS;
            case REPLAYED -> NpcProfileResultCode.REPLAYED;
            case RATE_LIMITED -> NpcProfileResultCode.RATE_LIMITED;
        };
    }

    /** Only our own NPC has an appearance to dress; anything else, or a dead one, is not there. */
    @Nullable
    static PlasticNpc ours(@Nullable Entity entity) {
        return entity instanceof PlasticNpc npc && npc.isAlive() ? npc : null;
    }

    static double distanceSquared(ServerPlayer player, @Nullable PlasticNpc npc) {
        return npc == null ? Double.MAX_VALUE : player.distanceToSqr(npc);
    }

    /** Operators, the host of a singleplayer or LAN world, and whoever placed her (ADR 017). */
    public static boolean canDress(ServerPlayer player, PlasticNpc npc) {
        var server = player.getServer();
        return NpcProfileAuthorization.canDress(
                server.getPlayerList().isOp(player.getGameProfile()),
                server.isSingleplayerOwner(player.getGameProfile()),
                npc.owner().map(player.getUUID()::equals).orElse(false));
    }

    private static void respond(ServerPlayer player, UUID npcId, long requestId, NpcProfileResultCode result,
                                NpcAppearance appearance, boolean canEdit) {
        PacketDistributor.sendToPlayer(player,
                new NpcAppearanceSnapshotPayload(npcId, requestId, result, appearance, canEdit));
    }
}
