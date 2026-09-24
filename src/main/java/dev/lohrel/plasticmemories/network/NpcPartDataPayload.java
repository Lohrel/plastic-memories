package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.npc.PartPixels;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server -> client: a drawn part's pixels, or none if the world does not have it. */
public record NpcPartDataPayload(String id, byte[] pixels) implements CustomPacketPayload {
    public static final Type<NpcPartDataPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "npc_part_data"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NpcPartDataPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUtf(payload.id(), NpcPartRequestPayload.MAX_ID);
                buffer.writeByteArray(payload.pixels());
            },
            buffer -> new NpcPartDataPayload(buffer.readUtf(NpcPartRequestPayload.MAX_ID),
                    buffer.readByteArray(PartPixels.BYTES)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
