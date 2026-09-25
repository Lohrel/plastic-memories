package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.network.NpcPartDataPayload;
import dev.lohrel.plasticmemories.network.NpcPartRequestPayload;
import dev.lohrel.plasticmemories.network.NpcPartUploadPayload;
import dev.lohrel.plasticmemories.network.NpcPartUploadResultPayload;
import dev.lohrel.plasticmemories.network.NpcProfileResultCode;
import dev.lohrel.plasticmemories.npc.PartPixels;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Drawn parts (ADR 018): keeps the ones a dresser uploads for an NPC, and sends any stored part to a
 * player who asks for it by name. The pixels are only ever bytes here, never decoded as an image.
 */
public final class NpcPartServerPayloadHandler {
    /** Refuses a replayed upload; the pace is FetchBudget's, below. */
    static final PlayerRequestLimiter UPLOAD_IDS = new PlayerRequestLimiter(0);
    /**
     * A look's parts (five at most: four layers and the bath wear) go one after another, each as soon
     * as the last is answered, which on a single-player world is well within one tick: all of them get
     * in, a flood does not.
     */
    static final FetchBudget UPLOADS = new FetchBudget(5);
    /** A few fetches per tick per player (clients send one per tick); 16 KB each. */
    static final FetchBudget FETCHES = new FetchBudget(4);

    private NpcPartServerPayloadHandler() {
    }

    public static void handleUpload(NpcPartUploadPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) {
            return;
        }
        if (payload.requestId() <= 0) {
            respond(player, payload, NpcProfileResultCode.INVALID_REQUEST, "");
            return;
        }
        NpcProfileResultCode admission = admitUpload(player.getUUID(), payload.requestId(),
                player.serverLevel().getGameTime());
        if (admission != NpcProfileResultCode.SUCCESS) {
            respond(player, payload, admission, "");
            return;
        }
        if (payload.pixels().length != PartPixels.BYTES) {
            respond(player, payload, NpcProfileResultCode.INVALID_REQUEST, "");
            return;
        }
        // Only someone who may dress this NPC may add to the world's parts, so storage is not open to all.
        PlasticNpc npc = NpcAppearanceServerPayloadHandler.ours(player.serverLevel().getEntity(payload.npcId()));
        boolean mayDress = npc != null && NpcAppearanceServerPayloadHandler.canDress(player, npc);
        NpcProfileResultCode verdict = NpcAppearanceServerPayloadHandler.vet(npc != null,
                NpcAppearanceServerPayloadHandler.distanceSquared(player, npc), mayDress, true);
        if (verdict != NpcProfileResultCode.SUCCESS) {
            respond(player, payload, verdict, "");
            return;
        }
        NpcPartsSavedData saved = NpcPartsSavedData.get(player.serverLevel());
        NpcPartStore.Stored stored = saved.store().put(payload.pixels(), player.getUUID(),
                player.serverLevel().getGameTime());
        if (stored.result() == NpcPartStore.Result.STORED) {
            saved.changed();
        }
        respond(player, payload, codeFor(stored.result()), stored.id());
    }

    static NpcProfileResultCode admitUpload(UUID playerId, long requestId, long gameTick) {
        if (UPLOAD_IDS.admit(playerId, requestId, gameTick) == PlayerRequestLimiter.Admission.REPLAYED) {
            return NpcProfileResultCode.REPLAYED;
        }
        return UPLOADS.allow(playerId, gameTick) ? NpcProfileResultCode.SUCCESS : NpcProfileResultCode.RATE_LIMITED;
    }

    public static void handleRequest(NpcPartRequestPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)
                || !PartPixels.isDrawnId(payload.id())
                || !FETCHES.allow(player.getUUID(), player.serverLevel().getGameTime())) {
            // A client whose request is dropped asks again after a while.
            return;
        }
        byte[] pixels = NpcPartsSavedData.get(player.serverLevel()).store().get(payload.id()).orElse(new byte[0]);
        PacketDistributor.sendToPlayer(player, new NpcPartDataPayload(payload.id(), pixels));
    }

    static NpcProfileResultCode codeFor(NpcPartStore.Result result) {
        return switch (result) {
            case STORED, ALREADY_STORED -> NpcProfileResultCode.SUCCESS;
            case PLAYER_LIMIT, WORLD_LIMIT -> NpcProfileResultCode.PART_LIMIT;
            case READ_ONLY -> NpcProfileResultCode.STORAGE_READ_ONLY;
        };
    }

    static void forgetPlayer(UUID playerId) {
        UPLOAD_IDS.forget(playerId);
        UPLOADS.forget(playerId);
        FETCHES.forget(playerId);
    }

    static void reset() {
        UPLOAD_IDS.clear();
        UPLOADS.clear();
        FETCHES.clear();
    }

    private static void respond(ServerPlayer player, NpcPartUploadPayload payload, NpcProfileResultCode result,
                                String id) {
        PacketDistributor.sendToPlayer(player,
                new NpcPartUploadResultPayload(payload.npcId(), payload.requestId(), result, id));
    }
}
