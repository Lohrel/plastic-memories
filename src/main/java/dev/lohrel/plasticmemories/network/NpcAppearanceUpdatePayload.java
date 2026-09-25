package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.NpcNames;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> server: "dress this NPC like this, and call her this". Checked in full on arrival
 * (NpcAppearance clamps and filters; NpcNames refuses what cannot be a name).
 */
public record NpcAppearanceUpdatePayload(UUID npcId, long requestId, NpcAppearance appearance, String name)
        implements CustomPacketPayload {
    /** Room for a name and then some: what is too long is refused on arrival, not cut. */
    private static final int MAX_NAME = NpcNames.MAX_LENGTH * 2;
    public static final Type<NpcAppearanceUpdatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "npc_appearance_update"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NpcAppearanceUpdatePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.npcId());
                buffer.writeLong(payload.requestId());
                NpcAppearance.write(buffer, payload.appearance());
                buffer.writeUtf(payload.name(), MAX_NAME);
            },
            buffer -> new NpcAppearanceUpdatePayload(buffer.readUUID(), buffer.readLong(), NpcAppearance.read(buffer),
                    buffer.readUtf(MAX_NAME)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
