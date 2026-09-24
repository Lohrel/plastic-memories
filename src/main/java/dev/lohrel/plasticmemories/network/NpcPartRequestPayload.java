package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client -> server: "send me this drawn part", for an NPC wearing one the client does not have. */
public record NpcPartRequestPayload(String id) implements CustomPacketPayload {
    /** A drawn part's name is 34 characters; a little room, no more. */
    public static final int MAX_ID = 40;
    public static final Type<NpcPartRequestPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "npc_part_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NpcPartRequestPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> buffer.writeUtf(payload.id(), MAX_ID),
            buffer -> new NpcPartRequestPayload(buffer.readUtf(MAX_ID)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
