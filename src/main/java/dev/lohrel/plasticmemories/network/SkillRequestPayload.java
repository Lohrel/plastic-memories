package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> server: "make this NPC do this skill". Deliberately carries no chat text.
 *
 * @param detail the skill's one bounded argument by name, such as which {@code Place} to show the
 *               player to, or which item and how many to bring ({@code ItemOrder}), or empty. The server
 *               parses it strictly and rejects anything unknown.
 * @param herOwn the NPC's own reply started it (ADR 031), not the player's words: it never takes over a task
 * @param hurry  the player's line said to hurry (ADR 033 §1, {@code HurryWords}): she runs on her way
 */
public record SkillRequestPayload(UUID npcId, long requestId, String skillId, String detail, boolean herOwn,
                                  boolean hurry)
        implements CustomPacketPayload {
    public SkillRequestPayload(UUID npcId, long requestId, String skillId, String detail) {
        this(npcId, requestId, skillId, detail, false, false);
    }

    /** Room for an item order (ADR 025): an id of up to 96 characters and a count. */
    public static final int MAX_DETAIL_LENGTH = 128;

    public static final Type<SkillRequestPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "skill_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SkillRequestPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.npcId());
                buffer.writeLong(payload.requestId());
                buffer.writeUtf(payload.skillId(), 16);
                buffer.writeUtf(payload.detail(), MAX_DETAIL_LENGTH);
                buffer.writeBoolean(payload.herOwn());
                buffer.writeBoolean(payload.hurry());
            },
            buffer -> new SkillRequestPayload(buffer.readUUID(), buffer.readLong(), buffer.readUtf(16),
                    buffer.readUtf(MAX_DETAIL_LENGTH), buffer.readBoolean(), buffer.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
