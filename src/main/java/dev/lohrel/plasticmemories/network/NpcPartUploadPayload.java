package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.npc.PartPixels;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> server: "keep this drawn part, for dressing this NPC" (ADR 018). Raw pixels, capped at one
 * part's size as they are read; the server names the part from the pixels, never trusting a name.
 */
public record NpcPartUploadPayload(UUID npcId, long requestId, byte[] pixels) implements CustomPacketPayload {
    public static final Type<NpcPartUploadPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "npc_part_upload"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NpcPartUploadPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.npcId());
                buffer.writeLong(payload.requestId());
                buffer.writeByteArray(payload.pixels());
            },
            buffer -> new NpcPartUploadPayload(buffer.readUUID(), buffer.readLong(),
                    buffer.readByteArray(PartPixels.BYTES)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
