package dev.lohrel.plasticmemories.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.Occasion;
import dev.lohrel.plasticmemories.npc.Outfit;
import dev.lohrel.plasticmemories.npc.OutfitSlot;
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

    @Test
    void anNpcFromBeforeAppearancesLoadsUndressedAndUnowned() throws Exception {
        NpcSaveData data = NpcSaveData.load(fixture());

        assertEquals(NpcAppearance.DEFAULT, data.appearance());
        assertTrue(data.owner().isEmpty());
    }

    @Test
    void theLookAndTheOwnerSurviveASave() {
        NpcSaveData data = new NpcSaveData();
        NpcAppearance look = NpcAppearance.DEFAULT.withSkin("tan").withSex(NpcAppearance.Sex.FEMALE);
        data.setAppearance(look);
        data.setOwner(PLAYER);

        NpcSaveData loaded = NpcSaveData.load(data.save());

        assertEquals(look, loaded.appearance());
        assertEquals(PLAYER, loaded.owner().orElseThrow());
    }

    /** A look made with parts or fields a newer build has must not be erased by an older build's save. */
    @Test
    void aLookThisBuildCannotReadIsSavedBackAsItWas() throws Exception {
        CompoundTag saved = TagParser.parseTag(
                "{version: 1, Appearance: {version: 3, Skin: \"freckled\", Hair: \"short_brown\", Glasses: \"round\"}}");

        CompoundTag again = NpcSaveData.load(saved).save().getCompound("Appearance");

        assertEquals("freckled", again.getString("Skin"));
        assertEquals("round", again.getString("Glasses"));
        assertEquals(3, again.getInt("version"));
    }

    /** A newer build may have changed what a field means; this build must not write its reading over it. */
    @Test
    void aLookFromANewerFormatCannotBeChangedHere() throws Exception {
        CompoundTag saved = TagParser.parseTag(
                "{version: 1, Appearance: {version: 3, Height: 1.7f, Skin: \"tan\"}}");
        NpcSaveData data = NpcSaveData.load(saved);

        assertTrue(data.appearanceReadOnly());
        assertFalse(data.setAppearance(NpcAppearance.DEFAULT.withSkin("dark")));
        assertEquals(1.7f, data.save().getCompound("Appearance").getFloat("Height"));
    }

    /** The world's copy is merged over the old one: a slot emptied, or an outfit taken away, must stay so. */
    @Test
    void anEmptiedSlotOrOutfitStaysEmptyAfterASave() {
        NpcSaveData data = NpcSaveData.load(new CompoundTag());
        NpcAppearance dressed = NpcAppearance.DEFAULT.withSkin("tan").withHair("bun_red").withClothes("tunic")
                .withOutfit(Occasion.SLEEPWEAR, Outfit.EMPTY.with(OutfitSlot.FULL, "robe"));
        data.setAppearance(dressed);
        NpcSaveData reloaded = NpcSaveData.load(data.save());

        reloaded.setAppearance(dressed.withClothes("").withOutfit(Occasion.SLEEPWEAR, null));
        NpcAppearance after = NpcSaveData.load(reloaded.save()).appearance();

        assertEquals("", after.clothes());
        assertEquals("bun_red", after.hair());
        assertFalse(after.outfits().containsKey(Occasion.SLEEPWEAR));
    }

    @Test
    void aLookFromThisFormatCanBeChanged() {
        NpcSaveData data = new NpcSaveData();

        assertFalse(data.appearanceReadOnly());
        assertTrue(data.setAppearance(NpcAppearance.DEFAULT.withSkin("dark")));
    }

    @Test
    void herHomeIsRememberedAndAnOlderSaveHasNone() throws Exception {
        assertEquals(java.util.Optional.empty(), NpcSaveData.load(fixture()).homeId());

        NpcSaveData data = new NpcSaveData();
        java.util.UUID home = java.util.UUID.randomUUID();
        data.setHomeId(home);
        assertEquals(java.util.Optional.of(home), NpcSaveData.load(data.save()).homeId());

        data.clearHomeId();
        assertEquals(java.util.Optional.empty(), NpcSaveData.load(data.save()).homeId());
    }

    /** The hotbar slot in her hand (ADR 027 §1) is kept; a save from before has her hold the first. */
    @Test
    void theSlotInHerHandSurvivesASave() throws Exception {
        NpcSaveData data = new NpcSaveData();
        data.setSelectedSlot(4);

        assertEquals(4, NpcSaveData.load(data.save()).selectedSlot());
        assertEquals(0, NpcSaveData.load(fixture()).selectedSlot());
        assertEquals(8, NpcSaveData.load(TagParser.parseTag("{version: 1, SelectedSlot: 99}")).selectedSlot(),
                "a slot past the hotbar is the last one in it");
    }

    /** Her experience (ADR 027 §1) is kept; a save from before has none. */
    @Test
    void herExperienceSurvivesASave() throws Exception {
        NpcSaveData data = new NpcSaveData();
        data.setExperience(352);

        assertEquals(352, NpcSaveData.load(data.save()).experience());
        assertEquals(0, NpcSaveData.load(fixture()).experience());
    }
}
