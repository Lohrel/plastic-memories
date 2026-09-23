package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Server -> client: how a skill request turned out. The skill is named so the message can be. */
public record SkillResultPayload(UUID npcId, long requestId, SkillId skill, SkillResultCode result)
        implements CustomPacketPayload {
    public static final Type<SkillResultPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "skill_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SkillResultPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.npcId());
                buffer.writeLong(payload.requestId());
                buffer.writeEnum(payload.skill());
                buffer.writeEnum(payload.result());
            },
            buffer -> new SkillResultPayload(buffer.readUUID(), buffer.readLong(),
                    read(buffer.readVarInt(), SkillId.values(), SkillId.NONE),
                    read(buffer.readVarInt(), SkillResultCode.values(), SkillResultCode.INVALID_REQUEST)));

    /**
     * Enums travel by ordinal, so a server with skills this build has never heard of would index
     * past the end of the array and take down the client's network thread. Unknown means unknown.
     */
    private static <T> T read(int ordinal, T[] values, T unknown) {
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : unknown;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
