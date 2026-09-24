package dev.lohrel.plasticmemories.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import org.junit.jupiter.api.Test;

/** The NPC's own saved fields (AGENTS.md: versioned, frozen fixture, unknown fields carried through). */
final class NpcSaveDataTest {
    private static final UUID PLAYER = UUID.fromString("00000000-0000-0000-0000-000000000001");

    private static CompoundTag fixture() throws Exception {
        try (var stream = NpcSaveDataTest.class.getResourceAsStream("/compat/plastic_npc_v1.snbt")) {
            return TagParser.parseTag(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    @Test
    void theFirstReleasedFormatStillLoads() throws Exception {
        NpcSaveData data = NpcSaveData.load(fixture());

        assertEquals(42, data.relationships().with(PLAYER));
        assertEquals(new BlockPos(10, 64, -20), data.home().orElseThrow());
        assertEquals("minecraft:overworld", data.homeDimension().orElseThrow());
        assertEquals(1, data.inventory().size(), "the inventory is carried as it was saved, slots and all");
    }

    /** An older build must not strip what a newer one saved. */
    @Test
    void whatThisBuildDoesNotKnowIsSavedAgainUntouched() throws Exception {
        CompoundTag saved = NpcSaveData.load(fixture()).save();

        assertEquals("written by a newer build", saved.getString("FutureField"));
        assertEquals("kept as it was", saved.getCompound("Relationships").getString("future-player-key"));
        assertEquals(NpcSaveData.VERSION, saved.getInt("version"));
    }

    @Test
    void aNewNpcSavesAVersionFromTheStart() {
        CompoundTag saved = new NpcSaveData().save();

        assertEquals(NpcSaveData.VERSION, saved.getInt("version"));
        assertTrue(saved.getCompound("Relationships").isEmpty());
    }
}
