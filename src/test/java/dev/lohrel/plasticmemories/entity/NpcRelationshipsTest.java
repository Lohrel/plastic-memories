package dev.lohrel.plasticmemories.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

final class NpcRelationshipsTest {
    private static final UUID PLAYER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-000000000002");

    /** Nobody starts out liked or disliked: a stranger is zero, as NpcState reads it. */
    @Test
    void everyoneStartsAsAStranger() {
        assertEquals(0, new NpcRelationships().with(PLAYER));
    }

    @Test
    void eachPlayerHasTheirOwn() {
        NpcRelationships relationships = new NpcRelationships();
        relationships.change(PLAYER, 30);

        assertEquals(30, relationships.with(PLAYER));
        assertEquals(0, relationships.with(OTHER));
    }

    @Test
    void staysWithinTheScaleNpcStateUses() {
        NpcRelationships relationships = new NpcRelationships();
        relationships.change(PLAYER, 500);
        relationships.change(OTHER, -500);

        assertEquals(100, relationships.with(PLAYER));
        assertEquals(-100, relationships.with(OTHER));
    }

    @Test
    void survivesBeingSavedWithTheWorld() {
        NpcRelationships relationships = new NpcRelationships();
        relationships.change(PLAYER, 42);
        CompoundTag saved = relationships.save();

        assertEquals(42, NpcRelationships.load(saved).with(PLAYER));
    }

    /** A save edited by hand, or from a future version, must not crash the NPC or break the scale. */
    @Test
    void ignoresWhatItCannotRead() {
        CompoundTag saved = new CompoundTag();
        saved.putString("not-a-uuid", "junk");
        saved.putInt(PLAYER.toString(), 9000);

        assertEquals(100, NpcRelationships.load(saved).with(PLAYER));
    }
}
