package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.npc.HomeContents;
import dev.lohrel.plasticmemories.npc.NpcDisposition;
import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcSnapshot;
import dev.lohrel.plasticmemories.npc.NpcState;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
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
    private static final int MAX_ITEM_ID_LENGTH = 193;
    /** Ten double chests of 54 stacks of 64: what an area can hold; more is shown as this many. */
    static final int MAX_COUNT = 10 * 54 * 64;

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
                buffer.writeVarInt(state.food());
                writeHome(buffer, payload.snapshot().home());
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
                int food = buffer.readVarInt();
                HomeContents home = readHome(buffer);
                return new NpcStatePayload(npcId, requestId, new NpcSnapshot(
                        new NpcState(identifier(profession), relationship, mood, energy,
                                activity(activity), disposition, night, food),
                        home));
            });

    /**
     * The activity ends up in the private prompt, so only the shape an NPC job actually has is
     * accepted: anything else is a server trying to write part of the prompt, and is dropped.
     */
    static Optional<String> activity(String value) {
        return value.matches("[A-Za-z_]{1,24}") ? Optional.of(value) : Optional.empty();
    }

    /** An item's registry id, "namespace:path": the client names it itself, so nothing else is let in. */
    static Optional<String> itemId(String value) {
        return value.matches("[a-z0-9_.-]{1,64}:[a-z0-9_./-]{1,128}") ? Optional.of(value) : Optional.empty();
    }

    private static void writeHome(RegistryFriendlyByteBuf buffer, HomeContents home) {
        buffer.writeEnum(home.access());
        writeStacks(buffer, home.carried());
        buffer.writeVarInt(home.areas().size());
        home.areas().forEach((area, stacks) -> {
            buffer.writeEnum(area);
            writeStacks(buffer, stacks);
        });
    }

    private static void writeStacks(RegistryFriendlyByteBuf buffer, List<HomeContents.Stack> stacks) {
        buffer.writeVarInt(stacks.size());
        stacks.forEach(stack -> {
            buffer.writeUtf(stack.itemId(), MAX_ITEM_ID_LENGTH);
            buffer.writeVarInt(stack.count());
        });
    }

    /** Read strictly: an unknown access or area, too many kinds, or a bad id or count is left out. */
    private static HomeContents readHome(RegistryFriendlyByteBuf buffer) {
        int access = buffer.readVarInt();
        List<HomeContents.Stack> carried = readStacks(buffer);
        int areaCount = buffer.readVarInt();
        if (areaCount < 0 || areaCount > HomeArea.values().length) {
            throw new IllegalArgumentException("Too many home areas: " + areaCount);
        }
        Map<HomeArea, List<HomeContents.Stack>> areas = new EnumMap<>(HomeArea.class);
        for (int i = 0; i < areaCount; i++) {
            int area = buffer.readVarInt();
            List<HomeContents.Stack> stacks = readStacks(buffer);
            if (area >= 0 && area < HomeArea.values().length) {
                areas.put(HomeArea.values()[area], stacks);
            }
        }
        if (access < 0 || access >= HomeContents.Access.values().length) {
            return HomeContents.unknown();
        }
        return new HomeContents(HomeContents.Access.values()[access], carried, areas);
    }

    private static List<HomeContents.Stack> readStacks(RegistryFriendlyByteBuf buffer) {
        int size = buffer.readVarInt();
        if (size < 0 || size > HomeContents.MAX_KINDS) {
            throw new IllegalArgumentException("Too many kinds of item: " + size);
        }
        List<HomeContents.Stack> stacks = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            String id = buffer.readUtf(MAX_ITEM_ID_LENGTH);
            int count = buffer.readVarInt();
            int bounded = count(count);
            if (bounded > 0) {
                itemId(id).ifPresent(valid -> stacks.add(new HomeContents.Stack(valid, bounded)));
            }
        }
        return stacks;
    }

    /** A count as the client takes it: none below one, and a huge one capped rather than lost. */
    static int count(int value) {
        return Math.max(0, Math.min(value, MAX_COUNT));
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
