package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.skill.ItemOrder;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> client: how a skill request turned out. The skill is named so the message can be.
 *
 * @param amount    for a fetch (ADR 025), how many she is bringing (STARTED) or brought (SUCCESS); else 0
 * @param shortfall for a fetch that brings fewer than asked, why
 */
public record SkillResultPayload(UUID npcId, long requestId, SkillId skill, SkillResultCode result, int amount,
                                 Shortfall shortfall, MealFact meal) implements CustomPacketPayload {
    public static final Type<SkillResultPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "skill_result"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SkillResultPayload> STREAM_CODEC = StreamCodec.of(
            (buffer, payload) -> {
                buffer.writeUUID(payload.npcId());
                buffer.writeLong(payload.requestId());
                buffer.writeEnum(payload.skill());
                buffer.writeEnum(payload.result());
                buffer.writeVarInt(payload.amount());
                buffer.writeEnum(payload.shortfall());
                buffer.writeEnum(payload.meal().note());
                // Why she could not cook: its ordinal plus one, 0 for nothing.
                buffer.writeVarInt(payload.meal().notCooked().map(code -> code.ordinal() + 1).orElse(0));
            },
            buffer -> new SkillResultPayload(buffer.readUUID(), buffer.readLong(),
                    read(buffer.readVarInt(), SkillId.values(), SkillId.NONE),
                    read(buffer.readVarInt(), SkillResultCode.values(), SkillResultCode.INVALID_REQUEST),
                    amount(buffer.readVarInt()), read(buffer.readVarInt(), Shortfall.values(), Shortfall.NONE),
                    meal(read(buffer.readVarInt(), MealFact.Note.values(), MealFact.Note.NONE), buffer.readVarInt())));

    public SkillResultPayload {
        amount = amount(amount);
        Objects.requireNonNull(shortfall, "shortfall");
        meal = meal == null ? MealFact.NONE : meal;
    }

    public SkillResultPayload(UUID npcId, long requestId, SkillId skill, SkillResultCode result, int amount,
                              Shortfall shortfall) {
        this(npcId, requestId, skill, result, amount, shortfall, MealFact.NONE);
    }

    /** A reason this build does not know is no reason, as for any enum sent by ordinal. */
    private static MealFact meal(MealFact.Note note, int notCooked) {
        SkillResultCode[] codes = SkillResultCode.values();
        return new MealFact(note, notCooked <= 0 || notCooked > codes.length
                ? java.util.Optional.empty() : java.util.Optional.of(codes[notCooked - 1]));
    }

    public SkillResultPayload(UUID npcId, long requestId, SkillId skill, SkillResultCode result, int amount) {
        this(npcId, requestId, skill, result, amount, Shortfall.NONE);
    }

    public SkillResultPayload(UUID npcId, long requestId, SkillId skill, SkillResultCode result) {
        this(npcId, requestId, skill, result, 0);
    }

    /** A count from the server is a number she will say: out of range, it is no count at all. */
    static int amount(int amount) {
        return amount < 0 || amount > ItemOrder.MAX_COUNT ? 0 : amount;
    }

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
