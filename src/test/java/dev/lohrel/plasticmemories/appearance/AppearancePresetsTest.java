package dev.lohrel.plasticmemories.appearance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
import dev.lohrel.plasticmemories.npc.Occasion;
import dev.lohrel.plasticmemories.npc.Outfit;
import dev.lohrel.plasticmemories.npc.OutfitSlot;
import dev.lohrel.plasticmemories.npc.PartPixels;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

final class AppearancePresetsTest {
    @TempDir
    Path folder;

    private AppearancePresets presets() {
        return new AppearancePresets(folder.resolve("presets.json"));
    }

    @Test
    void aSavedPresetComesBackWithEverySetting() throws Exception {
        NpcAppearance look = new NpcAppearance(0.5f, 1.2f, "tan", "blue", "bun_red", "dress", true, true, 1.3f,
                NpcAppearance.Sex.FEMALE, "robe");
        presets().save("Little Mia", look);

        List<AppearancePreset> saved = presets().list();

        assertEquals(1, saved.size());
        assertEquals("Little Mia", saved.get(0).name());
        assertEquals(look, saved.get(0).look());
    }

    @Test
    void savingUnderTheSameNameReplacesIt() throws Exception {
        presets().save("Mia", NpcAppearance.DEFAULT);
        presets().save("Mia", NpcAppearance.DEFAULT.withSkin("dark"));

        assertEquals(1, presets().list().size());
        assertEquals("dark", presets().list().get(0).look().skin());
    }

    @Test
    void aPresetCanBeDeleted() throws Exception {
        presets().save("Mia", NpcAppearance.DEFAULT);
        presets().save("Rin", NpcAppearance.DEFAULT);
        presets().delete("Mia");

        assertEquals(List.of("Rin"), presets().list().stream().map(AppearancePreset::name).toList());
    }

    @Test
    void aPresetCanBeRenamedKeepingItsLookAndPlace() throws Exception {
        presets().save("Mia", NpcAppearance.DEFAULT.withSkin("dark"));
        presets().save("Rin", NpcAppearance.DEFAULT);

        presets().rename("mia", "Mia in winter");

        assertEquals(List.of("Mia in winter", "Rin"), presets().list().stream().map(AppearancePreset::name).toList());
        assertEquals("dark", presets().list().get(0).look().skin());
    }

    @Test
    void renamingNeverReplacesAnotherPreset() throws Exception {
        presets().save("Mia", NpcAppearance.DEFAULT);
        presets().save("Rin", NpcAppearance.DEFAULT);

        assertThrows(IllegalArgumentException.class, () -> presets().rename("Mia", "rin"));
        assertThrows(IllegalArgumentException.class, () -> presets().rename("Nobody", "Someone"));
        assertThrows(IllegalArgumentException.class, () -> presets().rename("Mia", "  "));
        assertEquals(List.of("Mia", "Rin"), presets().list().stream().map(AppearancePreset::name).toList());
    }

    @Test
    void renamingCanChangeOnlyTheCapitals() throws Exception {
        presets().save("mia", NpcAppearance.DEFAULT);

        presets().rename("mia", "Mia");

        assertEquals(List.of("Mia"), presets().list().stream().map(AppearancePreset::name).toList());
        assertTrue(presets().exists("MIA"));
    }

    @Test
    void renamingKeepsFieldsFromANewerBuild() throws Exception {
        Files.writeString(folder.resolve("presets.json"), """
                {"version": 1, "presets": [
                  {"name": "Old", "sparkle": 3, "look": {"height": 1.0, "skin": "light", "glasses": "round"}}
                ]}""");

        presets().rename("Old", "Older");

        var json = JsonParser.parseString(Files.readString(folder.resolve("presets.json"))).getAsJsonObject();
        var old = json.getAsJsonArray("presets").get(0).getAsJsonObject();
        assertEquals("Older", old.get("name").getAsString());
        assertEquals(3, old.get("sparkle").getAsInt());
        assertEquals("round", old.getAsJsonObject("look").get("glasses").getAsString());
    }

    /** A saved look keeps every outfit (ADR 032), not only what the one-clothes-layer fields can say. */
    @Test
    void aPresetKeepsEveryOutfit() throws Exception {
        NpcAppearance look = NpcAppearance.DEFAULT.withSkin("tan").withHair("bun_red")
                .withOutfit(Occasion.SLEEPWEAR, Outfit.EMPTY.with(OutfitSlot.FULL, "robe")
                        .with(OutfitSlot.HAIR, Outfit.AS_EVERYDAY))
                .withOutfit(Occasion.SWIMWEAR, Outfit.EMPTY);
        presets().save("Mia", look);

        assertEquals(look, presets().list().get(0).look());
    }

    /** An older build rewrites only the one-clothes-layer fields: what it changed there must win. */
    @Test
    void aChangeMadeByAnOlderBuildIsKept() throws Exception {
        presets().save("Mia", NpcAppearance.DEFAULT.withSkin("tan").withHair("bun_red").withClothes("tunic")
                .withOutfit(Occasion.SLEEPWEAR, Outfit.EMPTY.with(OutfitSlot.FULL, "robe")));
        Path file = folder.resolve("presets.json");
        // As b71 saves over it: its own fields rewritten, the outfits it does not know left as they were.
        Files.writeString(file, Files.readString(file).replace("\"clothes\":\"tunic\"", "\"clothes\":\"dress\""));

        NpcAppearance look = presets().list().get(0).look();

        assertEquals("dress", look.clothes());
        assertEquals("bun_red", look.hair());
        assertEquals("robe", look.worn(Occasion.SLEEPWEAR).get(OutfitSlot.FULL), "what it could not see stays");
    }

    /** A top with no full outfit: an older build is shown the top, and reading it back changes nothing. */
    @Test
    void aTopIsWhatAnOlderBuildSeesAndReadsBackUnchanged() throws Exception {
        String top = dev.lohrel.plasticmemories.npc.PartPixels.idOf(new byte[dev.lohrel.plasticmemories.npc.PartPixels.BYTES]);
        NpcAppearance look = NpcAppearance.DEFAULT.withSkin("tan")
                .withOutfit(Occasion.EVERYDAY, Outfit.EMPTY.with(OutfitSlot.TOP, top));
        presets().save("Mia", look);

        assertTrue(Files.readString(folder.resolve("presets.json")).contains("\"clothes\":\"" + top + "\""));
        assertEquals(look, presets().list().get(0).look());
    }

    @Test
    void drawnPartsAreKeptByName() throws Exception {
        String drawn = PartPixels.idOf(new byte[PartPixels.BYTES]);
        presets().save("Drawn", NpcAppearance.DEFAULT.withSkin(drawn));

        assertEquals(drawn, presets().list().get(0).look().skin());
    }

    @Test
    void aNameMustBeShortAndNotBlank() {
        assertThrows(IllegalArgumentException.class, () -> presets().save("  ", NpcAppearance.DEFAULT));
        assertThrows(IllegalArgumentException.class, () -> presets().save("x".repeat(41), NpcAppearance.DEFAULT));
    }

    @Test
    void fieldsFromANewerBuildSurviveASave() throws Exception {
        Files.writeString(folder.resolve("presets.json"), """
                {"version": 1, "shared": true, "presets": [
                  {"name": "Old", "sparkle": 3, "look": {"height": 1.0, "skin": "light", "glasses": "round"}}
                ]}""");

        presets().save("New", NpcAppearance.DEFAULT);

        var json = JsonParser.parseString(Files.readString(folder.resolve("presets.json"))).getAsJsonObject();
        assertTrue(json.get("shared").getAsBoolean());
        var old = json.getAsJsonArray("presets").get(0).getAsJsonObject();
        assertEquals(3, old.get("sparkle").getAsInt());
        assertEquals("round", old.getAsJsonObject("look").get("glasses").getAsString());
    }

    /** Frozen: presets saved by the first release must load forever (AGENTS.md). */
    @Test
    void theFirstFormatStillLoads() throws Exception {
        try (var fixture = AppearancePresetsTest.class.getResourceAsStream("/compat/appearance_presets_v1.json")) {
            Files.write(folder.resolve("presets.json"), fixture.readAllBytes());
        }

        AppearancePreset mia = presets().list().get(0);

        assertEquals("Mia", mia.name());
        assertEquals(0.5f, mia.look().height());
        assertTrue(PartPixels.isDrawnId(mia.look().clothes()));
        assertEquals(NpcAppearance.Sex.FEMALE, mia.look().sex());
    }
}
