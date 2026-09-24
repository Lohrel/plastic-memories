package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server -> client: how an upload went, and the name the server gave the part. */
public record NpcPartUploadResultPayload(UUID npcId, long requestId, NpcProfileResultCode result, String id)
        implements CustomPacketPayload {
    public static final Type<NpcPartUploadResultPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "npc_part_upload_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NpcPartUploadResultPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.npcId());
                buffer.writeLong(payload.requestId());
                buffer.writeEnum(payload.result());
                buffer.writeUtf(payload.id(), NpcPartRequestPayload.MAX_ID);
            },
            buffer -> new NpcPartUploadResultPayload(buffer.readUUID(), buffer.readLong(),
                    buffer.readEnum(NpcProfileResultCode.class), buffer.readUtf(NpcPartRequestPayload.MAX_ID)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
