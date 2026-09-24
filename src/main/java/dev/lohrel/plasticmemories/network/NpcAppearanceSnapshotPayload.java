package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server -> client: an NPC's look, and whether this player may change it. */
public record NpcAppearanceSnapshotPayload(
        UUID npcId,
        long requestId,
        NpcProfileResultCode result,
        NpcAppearance appearance,
        boolean canEdit) implements CustomPacketPayload {
    public static final Type<NpcAppearanceSnapshotPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "npc_appearance_snapshot"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NpcAppearanceSnapshotPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.npcId());
                buffer.writeLong(payload.requestId());
                buffer.writeEnum(payload.result());
                NpcAppearance.write(buffer, payload.appearance());
                buffer.writeBoolean(payload.canEdit());
            },
            buffer -> new NpcAppearanceSnapshotPayload(buffer.readUUID(), buffer.readLong(),
                    buffer.readEnum(NpcProfileResultCode.class), NpcAppearance.read(buffer), buffer.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
