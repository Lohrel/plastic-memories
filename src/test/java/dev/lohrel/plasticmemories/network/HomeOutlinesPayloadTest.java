package dev.lohrel.plasticmemories.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.home.HomeBox;
import dev.lohrel.plasticmemories.home.HomeOutlines;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** The homes drawn for a player holding the deed: carried whole, and bounded as they are read. */
final class HomeOutlinesPayloadTest {
    private static RegistryFriendlyByteBuf buffer() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
    }

    @Test
    void homesAndTheirAreasRoundTrip() {
        HomeBox bounds = HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(10, 66, 10));
        HomeOutlines.Outline outline = new HomeOutlines.Outline(UUID.randomUUID(), bounds, Map.of(
                HomeArea.KITCHEN, List.of(HomeBox.of(new BlockPos(1, 60, 1), new BlockPos(4, 63, 4))),
                HomeArea.STORAGE, List.of(HomeBox.of(new BlockPos(5, 60, 1), new BlockPos(6, 62, 2)),
                        HomeBox.of(new BlockPos(7, 60, 1), new BlockPos(9, 62, 2)))));
        HomeOutlinesPayload sent = new HomeOutlinesPayload("minecraft:overworld", List.of(outline,
                new HomeOutlines.Outline(UUID.randomUUID(), bounds, Map.of()),
                // ADR 034 §3: the shower spot travels with its home.
                new HomeOutlines.Outline(UUID.randomUUID(), bounds, Map.of(), java.util.Optional.of(new BlockPos(2, 61, 2)))));
        RegistryFriendlyByteBuf buffer = buffer();

        HomeOutlinesPayload.STREAM_CODEC.encode(buffer, sent);

        assertEquals(sent, HomeOutlinesPayload.STREAM_CODEC.decode(buffer));
    }

    @Test
    void aBoxLargerThanAHomeMayBeIsRefused() {
        RegistryFriendlyByteBuf buffer = buffer();
        buffer.writeUtf("minecraft:overworld");
        buffer.writeVarInt(1);
        buffer.writeUUID(UUID.randomUUID());
        buffer.writeBlockPos(new BlockPos(0, 0, 0));
        buffer.writeBlockPos(new BlockPos(10_000, 60, 10));

        assertThrows(RuntimeException.class, () -> HomeOutlinesPayload.STREAM_CODEC.decode(buffer));
    }

    /** Drawn while the server keeps sending; gone a moment after the deed is put away. */
    @Test
    void outlinesAreDrawnOnlyWhileFresh() {
        HomeOutlines.Outline outline = new HomeOutlines.Outline(UUID.randomUUID(),
                HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(4, 63, 4)), Map.of());
        HomeOutlinesInbox.received("minecraft:overworld", List.of(outline), 1_000L);

        assertEquals(List.of(outline), HomeOutlinesInbox.fresh("minecraft:overworld", 1_500L, 1_000L));
        assertEquals(List.of(), HomeOutlinesInbox.fresh("minecraft:overworld", 5_000L, 1_000L));
        assertEquals(List.of(), HomeOutlinesInbox.fresh("minecraft:the_nether", 1_500L, 1_000L), "another world's homes");
        HomeOutlinesInbox.clear();
        assertEquals(List.of(), HomeOutlinesInbox.fresh("minecraft:overworld", 1_500L, 1_000L), "after leaving the world");
    }

    @Test
    void moreHomesThanAreEverSentAreRefusedAsTheyAreRead() {
        RegistryFriendlyByteBuf buffer = buffer();
        buffer.writeUtf("minecraft:overworld");
        buffer.writeVarInt(HomeOutlines.MAX_HOMES + 1);

        assertThrows(RuntimeException.class, () -> HomeOutlinesPayload.STREAM_CODEC.decode(buffer));
    }
}
