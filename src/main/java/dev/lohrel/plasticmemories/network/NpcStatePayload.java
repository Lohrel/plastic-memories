package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.npc.FoodAvailability;
import dev.lohrel.plasticmemories.npc.NpcDisposition;
import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcSnapshot;
import dev.lohrel.plasticmemories.npc.NpcState;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server -> client: how the NPC is doing, so the client can decide how it answers. No dialogue. */
public record NpcStatePayload(UUID npcId, long requestId, NpcSnapshot snapshot) implements CustomPacketPayload {
    private static final int MAX_PROFESSION_LENGTH = 64;
    private static final int MAX_ACTIVITY_LENGTH = 32;

    public static final Type<NpcStatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "npc_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, NpcStatePayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                NpcState state = payload.snapshot().state();
                buffer.writeUUID(payload.npcId());
                buffer.writeLong(payload.requestId());
                buffer.writeUtf(state.profession(), MAX_PROFESSION_LENGTH);
                buffer.writeVarInt(state.relationship());
                buffer.writeEnum(state.mood());
                buffer.writeVarInt(state.energy());
                buffer.writeUtf(state.currentActivity().orElse(""), MAX_ACTIVITY_LENGTH);
                buffer.writeEnum(state.disposition());
                buffer.writeBoolean(state.night());
                buffer.writeEnum(payload.snapshot().foodAvailability());
            },
            buffer -> {
                UUID npcId = buffer.readUUID();
                long requestId = buffer.readLong();
                String profession = buffer.readUtf(MAX_PROFESSION_LENGTH);
                int relationship = buffer.readVarInt();
                NpcMood mood = buffer.readEnum(NpcMood.class);
                int energy = buffer.readVarInt();
                String activity = buffer.readUtf(MAX_ACTIVITY_LENGTH);
                NpcDisposition disposition = buffer.readEnum(NpcDisposition.class);
                boolean night = buffer.readBoolean();
                FoodAvailability cook = buffer.readEnum(FoodAvailability.class);
                return new NpcStatePayload(npcId, requestId, new NpcSnapshot(
                        new NpcState(identifier(profession), relationship, mood, energy,
                                activity(activity), disposition, night),
                        cook));
            });

    /**
     * The activity ends up in the private prompt, so only the shape an NPC job actually has is
     * accepted: anything else is a server trying to write part of the prompt, and is dropped.
     */
    static Optional<String> activity(String value) {
        return value.matches("[A-Za-z_]{1,24}") ? Optional.of(value) : Optional.empty();
    }

    /** Professions are registry paths. Same reasoning as {@link #activity(String)}. */
    static String identifier(String value) {
        return value.matches("[a-z0-9_./-]{0,64}") ? value : "";
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
