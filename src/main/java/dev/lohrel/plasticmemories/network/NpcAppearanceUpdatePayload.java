package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Client -> server: "dress this NPC like this". Checked in full on arrival (NpcAppearance clamps and filters). */
public record NpcAppearanceUpdatePayload(UUID npcId, long requestId, NpcAppearance appearance)
        implements CustomPacketPayload {
    public static final Type<NpcAppearanceUpdatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "npc_appearance_update"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NpcAppearanceUpdatePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.npcId());
                buffer.writeLong(payload.requestId());
                NpcAppearance.write(buffer, payload.appearance());
            },
            buffer -> new NpcAppearanceUpdatePayload(buffer.readUUID(), buffer.readLong(), NpcAppearance.read(buffer)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
