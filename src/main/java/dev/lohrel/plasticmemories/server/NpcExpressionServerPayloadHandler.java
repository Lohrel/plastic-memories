package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.network.NpcExpressionRequestPayload;
import dev.lohrel.plasticmemories.npc.ExpressionState;
import dev.lohrel.plasticmemories.npc.NpcExpression;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Shows the face an NPC makes as it answers a player (ADR 019). The player must be near our NPC and
 * ask only for a face a reply can have; no answer is sent back, as nothing depends on it.
 */
public final class NpcExpressionServerPayloadHandler {
    /** A second between faces per player: one per reply is all a conversation needs. */
    private static final PlayerRequestLimiter LIMITER = new PlayerRequestLimiter(20);
    /** How long a reply's face lasts: about as long as it takes to read the reply. */
    private static final int FACE_TICKS = 100;

    private NpcExpressionServerPayloadHandler() {
    }

    public static void handle(NpcExpressionRequestPayload payload, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)
                || !LIMITER.allowPacket(player.getUUID(), player.serverLevel().getGameTime())) {
            return;
        }
        PlasticNpc npc = NpcAppearanceServerPayloadHandler.ours(player.serverLevel().getEntity(payload.npcId()));
        if (accepts(npc != null, NpcAppearanceServerPayloadHandler.distanceSquared(player, npc), payload.expression())) {
            npc.express(payload.expression(), ExpressionState.Source.CONVERSATION, FACE_TICKS);
        }
    }

    static boolean accepts(boolean ourNpc, double distanceSquared, NpcExpression expression) {
        return ourNpc && distanceSquared <= ServerNpcs.INTERACTION_RANGE_SQUARED && expression.fromConversation();
    }

    static void forgetPlayer(UUID playerId) {
        LIMITER.forget(playerId);
    }

    static void reset() {
        LIMITER.clear();
    }
}
