package dev.lohrel.plasticmemories.appearance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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

final class WardrobeTest {
    @TempDir
    Path folder;

    private static String part(int value) {
        byte[] pixels = new byte[PartPixels.BYTES];
        pixels[0] = (byte) value;
        pixels[3] = (byte) 255;
        return PartPixels.idOf(pixels);
    }

    private static final String HOODIE = part(1);
    private static final String HOODIE_REDRAWN = part(2);
    private static final String JEANS = part(3);

    private Wardrobe wardrobe() {
        return new Wardrobe(folder.resolve("wardrobe.json"), new AppearancePresets(folder.resolve("presets.json")));
    }

    private static Wardrobe.Found found(ItemKind kind, String name, String pixels) {
        return new Wardrobe.Found(kind, name, pixels);
    }

    @Test
    void filesBecomeItemsWithIdsOfTheirOwn() {
        List<WardrobeItem> items = wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE),
                found(ItemKind.BOTTOM, "Jeans", JEANS)));

        assertEquals(2, items.size());
        assertNotEquals(items.get(0).id(), items.get(1).id());
        assertEquals(items, wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE),
                found(ItemKind.BOTTOM, "Jeans", JEANS))), "the same files are the same items next time");
    }

    /** Redrawn, it is the same item with a new picture, and remembers the one it replaced. */
    @Test
    void aRedrawnItemKeepsItsIdAndRemembersItsOldPicture() {
        WardrobeItem before = wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE))).get(0);

        WardrobeItem after = wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE_REDRAWN))).get(0);

        assertEquals(before.id(), after.id());
        assertEquals(HOODIE_REDRAWN, after.pixels());
        assertEquals(List.of(HOODIE), after.replaced());
        assertEquals(after, wardrobe().itemWearing(HOODIE).orElseThrow(), "found by its old picture too");
    }

    @Test
    void aRenamedItemKeepsItsId() {
        WardrobeItem before = wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE))).get(0);
        wardrobe().renamed(ItemKind.TOP, "Blue hoodie", "Navy hoodie");

        WardrobeItem after = wardrobe().sync(List.of(found(ItemKind.TOP, "Navy hoodie", HOODIE))).get(0);

        assertEquals(before.id(), after.id());
        assertEquals("Navy hoodie", after.name());
    }

    @Test
    void aDeletedFileIsNoLongerAnItem() {
        wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE)));

        assertEquals(List.of(), wardrobe().sync(List.of()));
        assertTrue(wardrobe().itemWearing(HOODIE).isEmpty());
    }

    /** A saved outfit names its items, so it wears the newest picture of each (ADR 032 §5). */
    @Test
    void aSavedOutfitWearsTheNewestVersionOfItsItems() throws Exception {
        wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE)));
        Outfit casual = Outfit.EMPTY.with(OutfitSlot.TOP, HOODIE).with(OutfitSlot.HAIR, "bun_red");
        wardrobe().saveOutfit("Casual", casual);

        wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE_REDRAWN)));

        Outfit worn = wardrobe().outfit(wardrobe().outfits().get(0));
        assertEquals(HOODIE_REDRAWN, worn.get(OutfitSlot.TOP));
        assertEquals("bun_red", worn.get(OutfitSlot.HAIR));
    }

    /** A part no item has (built in, or taken from someone) is kept as it is; a deleted item's last picture too. */
    @Test
    void partsWithoutAnItemAreKeptAsTheyAre() throws Exception {
        wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE)));
        wardrobe().saveOutfit("Casual", Outfit.EMPTY.with(OutfitSlot.TOP, HOODIE).with(OutfitSlot.BOTTOM, JEANS));
        wardrobe().sync(List.of());

        Outfit worn = wardrobe().outfit(wardrobe().outfits().get(0));

        assertEquals(HOODIE, worn.get(OutfitSlot.TOP));
        assertEquals(JEANS, worn.get(OutfitSlot.BOTTOM));
    }

    @Test
    void aSavedLookWearsTheNewestVersionToo() throws Exception {
        wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE)));
        NpcAppearance mia = NpcAppearance.DEFAULT.withSkin("tan")
                .withOutfit(Occasion.SLEEPWEAR, Outfit.EMPTY.with(OutfitSlot.TOP, HOODIE));
        wardrobe().saveLook("Mia", mia);

        wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE_REDRAWN)));

        NpcAppearance worn = wardrobe().look(wardrobe().looks().get(0));
        assertEquals(HOODIE_REDRAWN, worn.worn(Occasion.SLEEPWEAR).get(OutfitSlot.TOP));
        assertEquals("tan", worn.skin());
    }

    /** What an NPC wears that has a newer version here: offered when her wardrobe opens (ADR 032 §5). */
    @Test
    void anOutdatedLookIsBroughtUpToDate() {
        wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE)));
        NpcAppearance old = NpcAppearance.DEFAULT.withOutfit(Occasion.EVERYDAY,
                Outfit.EMPTY.with(OutfitSlot.TOP, HOODIE).with(OutfitSlot.BOTTOM, JEANS));
        wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE_REDRAWN)));

        assertEquals(List.of("Blue hoodie"), wardrobe().outdatedIn(old).stream().map(WardrobeItem::name).toList());
        NpcAppearance updated = wardrobe().upToDate(old);
        assertEquals(HOODIE_REDRAWN, updated.worn(Occasion.EVERYDAY).get(OutfitSlot.TOP));
        assertEquals(JEANS, updated.worn(Occasion.EVERYDAY).get(OutfitSlot.BOTTOM));
        assertEquals(List.of(), wardrobe().outdatedIn(updated));
    }

    @Test
    void savedOutfitsAndLooksCanBeRenamedButNeverOverAnother() throws Exception {
        wardrobe().saveOutfit("Casual", Outfit.EMPTY);
        wardrobe().saveOutfit("Pyjamas", Outfit.EMPTY);
        wardrobe().renameOutfit("casual", "Weekend");

        assertEquals(List.of("Weekend", "Pyjamas"), wardrobe().outfits().stream().map(Wardrobe.SavedOutfit::name).toList());
        assertThrows(IllegalArgumentException.class, () -> wardrobe().renameOutfit("Weekend", "pyjamas"));
        assertTrue(wardrobe().outfitExists("PYJAMAS"));
        wardrobe().deleteOutfit("Pyjamas");
        assertFalse(wardrobe().outfitExists("Pyjamas"));

        wardrobe().saveLook("Mia", NpcAppearance.DEFAULT);
        wardrobe().renameLook("Mia", "Mia in winter");
        assertEquals(List.of("Mia in winter"), wardrobe().looks().stream().map(Wardrobe.SavedLook::name).toList());
    }

    /** Today's presets become saved looks the first time, naming the items they wear; presets.json stays. */
    @Test
    void todaysPresetsBecomeSavedLooks() throws Exception {
        try (var fixture = WardrobeTest.class.getResourceAsStream("/compat/appearance_presets_v1.json")) {
            Files.write(folder.resolve("presets.json"), fixture.readAllBytes());
        }
        String miaClothes = new AppearancePresets(folder.resolve("presets.json")).list().get(0).look().clothes();

        wardrobe().sync(List.of(found(ItemKind.FULL, "Mia dress", miaClothes)));
        wardrobe().sync(List.of(found(ItemKind.FULL, "Mia dress", HOODIE)));

        Wardrobe.SavedLook mia = wardrobe().looks().get(0);
        assertEquals("Mia", mia.name());
        assertEquals(HOODIE, wardrobe().look(mia).clothes(), "adopted naming the item, so it follows the redraw");
        assertTrue(Files.exists(folder.resolve("presets.json")));
        wardrobe().deleteLook("Mia");
        wardrobe().sync(List.of());
        assertEquals(List.of(), wardrobe().looks(), "adopted once, not again after a delete");
    }

    @Test
    void fieldsFromANewerBuildSurviveASave() throws Exception {
        Files.writeString(folder.resolve("wardrobe.json"), """
                {"version": 1, "adoptedPresets": true, "sparkle": 3,
                 "items": [{"id": "a", "kind": "top", "name": "Blue hoodie", "pixels": "%s", "replaced": [], "tag": "x"}],
                 "outfits": [], "looks": []}""".formatted(HOODIE));

        wardrobe().saveOutfit("Casual", Outfit.EMPTY);
        wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE)));

        var json = JsonParser.parseString(Files.readString(folder.resolve("wardrobe.json"))).getAsJsonObject();
        assertEquals(3, json.get("sparkle").getAsInt());
        var item = json.getAsJsonArray("items").get(0).getAsJsonObject();
        assertEquals("a", item.get("id").getAsString());
        assertEquals("x", item.get("tag").getAsString());
    }

    /** Frozen: the first wardrobe format must load forever (AGENTS.md). */
    @Test
    void theFirstFormatStillLoads() throws Exception {
        try (var fixture = WardrobeTest.class.getResourceAsStream("/compat/wardrobe_v1.json")) {
            Files.write(folder.resolve("wardrobe.json"), fixture.readAllBytes());
        }
        String hoodie = "c:0c81ba1fe92dd2846fafad0d4ee055ff";

        WardrobeItem item = wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", hoodie))).get(0);

        assertEquals("1b0e0c1e-0000-4000-8000-000000000001", item.id());
        assertEquals("Casual", wardrobe().outfits().get(0).name());
        assertEquals(hoodie, wardrobe().outfit(wardrobe().outfits().get(0)).get(OutfitSlot.TOP));
        assertEquals("Mia", wardrobe().looks().get(0).name());
        assertEquals(hoodie, wardrobe().look(wardrobe().looks().get(0)).worn(Occasion.EVERYDAY).get(OutfitSlot.TOP));
    }

    /** A copy still wearing the picture its original was redrawn from is not behind: it is its own item. */
    @Test
    void aCopysCurrentPictureIsNotAnOldPictureOfItsOriginal() {
        wardrobe().sync(List.of(found(ItemKind.HAT, "A", HOODIE), found(ItemKind.HAT, "B", HOODIE)));
        wardrobe().sync(List.of(found(ItemKind.HAT, "A", HOODIE_REDRAWN), found(ItemKind.HAT, "B", HOODIE)));
        NpcAppearance wearingB = NpcAppearance.DEFAULT.withOutfit(Occasion.EVERYDAY, Outfit.EMPTY.with(OutfitSlot.HAT, HOODIE));

        assertEquals(List.of(), wardrobe().outdatedIn(wearingB));
        assertEquals(wearingB, wardrobe().upToDate(wearingB));
    }

    /** A folder that could not be read in full keeps the items it did not list: they are not gone. */
    @Test
    void aFolderReadOnlyInPartKeepsItsOtherItems() {
        WardrobeItem hoodie = wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE),
                found(ItemKind.BOTTOM, "Jeans", JEANS))).get(0);

        List<WardrobeItem> items = wardrobe().sync(List.of(found(ItemKind.BOTTOM, "Jeans", JEANS)),
                java.util.Set.of(ItemKind.TOP));

        assertEquals(2, items.size());
        assertEquals(hoodie, wardrobe().itemWearing(HOODIE).orElseThrow());
        assertEquals(1, wardrobe().sync(List.of(found(ItemKind.BOTTOM, "Jeans", JEANS))).size(), "read in full: gone");
    }

    /** Items of a kind a newer build has are written back as they were, not dropped. */
    @Test
    void itemsThisBuildCannotReadAreKept() throws Exception {
        Files.writeString(folder.resolve("wardrobe.json"), """
                {"version": 1, "adoptedPresets": true,
                 "items": [{"id": "g", "kind": "gloves", "name": "Red gloves", "pixels": "%s", "replaced": []}, 7],
                 "outfits": [], "looks": []}""".formatted(HOODIE));

        wardrobe().sync(List.of(found(ItemKind.TOP, "Blue hoodie", HOODIE)));

        var items = JsonParser.parseString(Files.readString(folder.resolve("wardrobe.json"))).getAsJsonObject()
                .getAsJsonArray("items");
        assertEquals(3, items.size());
        assertTrue(items.toString().contains("\"kind\":\"gloves\""), items.toString());
    }

    /** Renamed over another part's name (replacing it), the renamed item keeps its id; the replaced one goes. */
    @Test
    void renamingOverAnotherPartKeepsTheRenamedItem() {
        List<WardrobeItem> before = wardrobe().sync(List.of(found(ItemKind.HAT, "A", HOODIE), found(ItemKind.HAT, "B", JEANS)));
        wardrobe().renamed(ItemKind.HAT, "A", "B");

        List<WardrobeItem> after = wardrobe().sync(List.of(found(ItemKind.HAT, "B", HOODIE)));

        assertEquals(1, after.size());
        assertEquals(before.get(0).id(), after.get(0).id());
    }

    @Test
    void whetherALookCanBeSavedCountsEveryEntry() throws Exception {
        assertTrue(wardrobe().canSaveLook("Mia"));
        for (int i = 0; i < Wardrobe.MAX_SAVED; i++) {
            wardrobe().saveLook("Look " + i, NpcAppearance.DEFAULT);
        }
        assertFalse(wardrobe().canSaveLook("Mia"));
        assertTrue(wardrobe().canSaveLook("look 3"), "replacing one is always possible");
    }
}
