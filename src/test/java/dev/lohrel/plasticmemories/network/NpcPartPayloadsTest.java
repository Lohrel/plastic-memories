package dev.lohrel.plasticmemories.network;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.lohrel.plasticmemories.npc.PartPixels;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** What a hostile client could send: nothing bigger than one part, no name longer than a part's. */
final class NpcPartPayloadsTest {
    private static RegistryFriendlyByteBuf buffer() {
        return new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
    }

    @Test
    void aPartRoundTrips() {
        byte[] pixels = new byte[PartPixels.BYTES];
        pixels[7] = 9;
        RegistryFriendlyByteBuf buffer = buffer();
        NpcPartUploadPayload.STREAM_CODEC.encode(buffer, new NpcPartUploadPayload(UUID.randomUUID(), 1, pixels));

        assertArrayEquals(pixels, NpcPartUploadPayload.STREAM_CODEC.decode(buffer).pixels());
    }

    @Test
    void anUploadLargerThanOnePartIsRefusedAsItIsRead() {
        RegistryFriendlyByteBuf buffer = buffer();
        buffer.writeUUID(UUID.randomUUID());
        buffer.writeLong(1);
        buffer.writeByteArray(new byte[PartPixels.BYTES + 1]);

        assertThrows(RuntimeException.class, () -> NpcPartUploadPayload.STREAM_CODEC.decode(buffer));
    }

    @Test
    void anOverlongPartNameIsRefused() {
        RegistryFriendlyByteBuf buffer = buffer();
        buffer.writeUtf("c".repeat(500));

        assertThrows(RuntimeException.class, () -> NpcPartRequestPayload.STREAM_CODEC.decode(buffer));
    }

    @Test
    void anExpressionRequestRoundTripsAndAnUnknownFaceIsNeutral() {
        RegistryFriendlyByteBuf buffer = buffer();
        UUID npc = UUID.randomUUID();
        NpcExpressionRequestPayload.STREAM_CODEC.encode(buffer,
                new NpcExpressionRequestPayload(npc, dev.lohrel.plasticmemories.npc.NpcExpression.HAPPY));
        org.junit.jupiter.api.Assertions.assertEquals(dev.lohrel.plasticmemories.npc.NpcExpression.HAPPY,
                NpcExpressionRequestPayload.STREAM_CODEC.decode(buffer).expression());

        RegistryFriendlyByteBuf hostile = buffer();
        hostile.writeUUID(npc);
        hostile.writeVarInt(1000);
        org.junit.jupiter.api.Assertions.assertEquals(dev.lohrel.plasticmemories.npc.NpcExpression.NEUTRAL,
                NpcExpressionRequestPayload.STREAM_CODEC.decode(hostile).expression());
    }
}
