package dev.lohrel.plasticmemories.appearance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import dev.lohrel.plasticmemories.npc.NpcAppearance;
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
