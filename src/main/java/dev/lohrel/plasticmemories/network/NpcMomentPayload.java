package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> client: something happened to this NPC that she speaks up about (ADR 036 §2), sent to her
 * owner only. What she says is her reply model's, on the owner's client.
 *
 * @param item what it was about, as a registry id (the raw food she ate)
 */
public record NpcMomentPayload(UUID npcId, Kind kind, ResourceLocation item) implements CustomPacketPayload {
    public static final Type<NpcMomentPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "npc_moment"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NpcMomentPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.npcId());
                buffer.writeVarInt(payload.kind().ordinal());
                buffer.writeResourceLocation(payload.item());
            },
            buffer -> {
                UUID npc = buffer.readUUID();
                int kind = buffer.readVarInt();
                ResourceLocation item = buffer.readResourceLocation();
                // A moment this build does not know is no moment: it is dropped, never guessed.
                return new NpcMomentPayload(npc, kind >= 0 && kind < Kind.values().length
                        ? Kind.values()[kind] : Kind.UNKNOWN, item);
            });

    /** Sent by ordinal: only append. */
    public enum Kind {
        /** Not one this build knows. */
        UNKNOWN,
        /** Starving, with nothing else, she ate raw or spoiled food (ADR 036 §1.6). */
        ATE_RAW_STARVING
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
