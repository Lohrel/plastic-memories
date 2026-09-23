package dev.lohrel.plasticmemories.network;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

final class NpcDangerInboxTest {
    private static final ResourceLocation ZOMBIE = ResourceLocation.withDefaultNamespace("zombie");

    @AfterEach
    void empty() {
        NpcDangerInbox.clear();
    }

    @Test
    void whatWasRecordedComesBackOnce() {
        UUID npc = UUID.randomUUID();
        NpcDangerInbox.record(npc, ZOMBIE);

        assertEquals(1, NpcDangerInbox.drain().size());
        assertTrue(NpcDangerInbox.drain().isEmpty(), "draining takes them");
    }

    /** A raid produces these faster than anyone reads them, and the newest matter most. */
    @Test
    void aFloodKeepsOnlyTheLatest() {
        for (int alarm = 0; alarm < 40; alarm++) {
            NpcDangerInbox.record(UUID.randomUUID(), ZOMBIE);
        }

        assertEquals(8, NpcDangerInbox.drain().size());
    }
}
