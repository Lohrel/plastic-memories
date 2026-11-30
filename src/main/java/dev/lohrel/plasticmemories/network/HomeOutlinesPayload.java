package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.home.Home;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.home.HomeBox;
import dev.lohrel.plasticmemories.home.HomeOutlines;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> client: the homes a player holding the Home Deed is shown in this dimension (HomeOutlines decides
 * which), with their areas, so the client can draw them. Only boxes: nothing of what the homes hold.
 */
public record HomeOutlinesPayload(String dimension, List<HomeOutlines.Outline> outlines) implements CustomPacketPayload {
    /** A dimension's id, "namespace:path": no longer than a registry id may sensibly be. */
    static final int MAX_DIMENSION_LENGTH = 256;

    public static final Type<HomeOutlinesPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PlasticMemories.MOD_ID, "home_outlines"));
    public static final StreamCodec<RegistryFriendlyByteBuf, HomeOutlinesPayload> STREAM_CODEC = StreamCodec.of(
            HomeOutlinesPayload::write, HomeOutlinesPayload::read);

    public HomeOutlinesPayload {
        outlines = List.copyOf(outlines);
    }

    private static void write(RegistryFriendlyByteBuf buffer, HomeOutlinesPayload payload) {
        buffer.writeUtf(payload.dimension(), MAX_DIMENSION_LENGTH);
        buffer.writeVarInt(payload.outlines().size());
        for (HomeOutlines.Outline outline : payload.outlines()) {
            buffer.writeUUID(outline.homeId());
            writeBox(buffer, outline.bounds());
            buffer.writeVarInt(outline.areas().size());
            outline.areas().forEach((area, boxes) -> {
                buffer.writeVarInt(area.ordinal());
                buffer.writeVarInt(boxes.size());
                boxes.forEach(box -> writeBox(buffer, box));
            });
            buffer.writeBoolean(outline.shower().isPresent());
            outline.shower().ifPresent(buffer::writeBlockPos);
        }
    }

    private static HomeOutlinesPayload read(RegistryFriendlyByteBuf buffer) {
        String dimension = buffer.readUtf(MAX_DIMENSION_LENGTH);
        List<HomeOutlines.Outline> outlines = new ArrayList<>();
        int homes = bounded(buffer.readVarInt(), HomeOutlines.MAX_HOMES, "homes");
        for (int h = 0; h < homes; h++) {
            var id = buffer.readUUID();
            HomeBox bounds = readBox(buffer);
            Map<HomeArea, List<HomeBox>> areas = new EnumMap<>(HomeArea.class);
            int count = bounded(buffer.readVarInt(), HomeArea.values().length, "areas");
            for (int a = 0; a < count; a++) {
                int ordinal = buffer.readVarInt();
                if (ordinal < 0 || ordinal >= HomeArea.values().length) {
                    throw new DecoderException("Unknown home area " + ordinal);
                }
                List<HomeBox> boxes = new ArrayList<>();
                int parts = bounded(buffer.readVarInt(), Home.MAX_BOXES_PER_AREA, "area parts");
                for (int p = 0; p < parts; p++) {
                    boxes.add(readBox(buffer));
                }
                areas.put(HomeArea.values()[ordinal], List.copyOf(boxes));
            }
            java.util.Optional<net.minecraft.core.BlockPos> shower = buffer.readBoolean()
                    ? java.util.Optional.of(buffer.readBlockPos()) : java.util.Optional.empty();
            outlines.add(new HomeOutlines.Outline(id, bounds, areas, shower));
        }
        return new HomeOutlinesPayload(dimension, outlines);
    }

    private static int bounded(int count, int maximum, String what) {
        if (count < 0 || count > maximum) {
            throw new DecoderException("Too many " + what + ": " + count);
        }
        return count;
    }

    private static void writeBox(RegistryFriendlyByteBuf buffer, HomeBox box) {
        buffer.writeBlockPos(box.min());
        buffer.writeBlockPos(box.max());
    }

    /** A box out of order, or larger than a home may be, is refused here rather than drawn. */
    private static HomeBox readBox(RegistryFriendlyByteBuf buffer) {
        HomeBox box;
        try {
            box = new HomeBox(buffer.readBlockPos(), buffer.readBlockPos());
        } catch (IllegalArgumentException invalid) {
            throw new DecoderException("Invalid home box", invalid);
        }
        if (!box.withinLimits()) {
            throw new DecoderException("Home box too large");
        }
        return box;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
