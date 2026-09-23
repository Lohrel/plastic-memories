package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> client: something hostile has decided to come for this NPC.
 *
 * <p>Public information — anyone standing there can see the zombie — so it goes to everyone nearby
 * and carries nothing but who is being hunted and by what.
 */
public record NpcDangerPayload(UUID npcId, ResourceLocation attacker) implements CustomPacketPayload {
    public static final Type<NpcDangerPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "npc_danger"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NpcDangerPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.npcId());
                buffer.writeResourceLocation(payload.attacker());
            },
            buffer -> new NpcDangerPayload(buffer.readUUID(), buffer.readResourceLocation()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
