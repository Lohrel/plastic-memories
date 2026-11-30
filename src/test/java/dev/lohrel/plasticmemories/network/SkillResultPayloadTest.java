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

    @Test
    void whatTheClockMadeOfItTravelsWithIt() {
        SkillResultPayload sent = new SkillResultPayload(UUID.randomUUID(), 5L, SkillId.GIVE_FOOD,
                SkillResultCode.STARTED, 1, Shortfall.NONE,
                new MealFact(MealFact.Note.LUNCH_NOT_COOKED, java.util.Optional.of(SkillResultCode.NO_FUEL)));
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);

        SkillResultPayload.STREAM_CODEC.encode(buffer, sent);

        assertEquals(sent, SkillResultPayload.STREAM_CODEC.decode(buffer));
        assertEquals(MealFact.NONE, new SkillResultPayload(UUID.randomUUID(), 4L, SkillId.HUG, SkillResultCode.SUCCESS)
                .meal());
    }
}
