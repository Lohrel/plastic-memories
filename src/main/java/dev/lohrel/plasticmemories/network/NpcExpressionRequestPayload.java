package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.npc.NpcExpression;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> server: the face an NPC makes as it answers this player (ADR 019), from the reply's tone.
 * Only the expression travels, never words; an unknown value reads as NEUTRAL, which is ignored.
 */
public record NpcExpressionRequestPayload(UUID npcId, NpcExpression expression) implements CustomPacketPayload {
    public static final Type<NpcExpressionRequestPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "npc_expression_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NpcExpressionRequestPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.npcId());
                buffer.writeVarInt(payload.expression().ordinal());
            },
            buffer -> new NpcExpressionRequestPayload(buffer.readUUID(), NpcExpression.byOrdinal(buffer.readVarInt())));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
