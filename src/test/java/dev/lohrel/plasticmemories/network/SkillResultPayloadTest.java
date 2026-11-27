package dev.lohrel.plasticmemories.network;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lohrel.plasticmemories.skill.SkillId;
import io.netty.buffer.Unpooled;
import java.util.UUID;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import org.junit.jupiter.api.Test;

/** The server's answer carries why she brings fewer than asked; anything unknown reads as no reason. */
final class SkillResultPayloadTest {
    @Test
    void whyFewerTravelsWithTheCount() {
        SkillResultPayload sent = new SkillResultPayload(UUID.randomUUID(), 4L, SkillId.FETCH_ITEM,
                SkillResultCode.STARTED, 7, Shortfall.ONLY_THERE);
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);

        SkillResultPayload.STREAM_CODEC.encode(buffer, sent);

        assertEquals(sent, SkillResultPayload.STREAM_CODEC.decode(buffer));
        assertEquals(Shortfall.NONE, new SkillResultPayload(UUID.randomUUID(), 4L, SkillId.HUG, SkillResultCode.SUCCESS)
                .shortfall());
    }
}
