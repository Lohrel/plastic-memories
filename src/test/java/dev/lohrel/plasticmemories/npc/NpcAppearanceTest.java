package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.npc.NpcAppearance.Sex;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

final class NpcAppearanceTest {
    /** A slider moved and put back lands near, not on, the value it had: that is no change. */
    @Test
    void aLookIsTheSameWhenItsSlidersAreWithinHalfAPercent() {
        NpcAppearance look = NpcAppearance.DEFAULT;
        NpcAppearance nudgedBack = new NpcAppearance(look.height() + 0.001f, look.build() - 0.001f, look.skin(),
                look.eyes(), look.hair(), look.clothes(), look.slimArms(), look.chest(), look.chestSize() + 0.001f,
                look.sex(), look.bathwear());
        NpcAppearance taller = new NpcAppearance(look.height() + 0.05f, look.build(), look.skin(), look.eyes(),
                look.hair(), look.clothes(), look.slimArms(), look.chest(), look.chestSize(), look.sex(), look.bathwear());

        assertTrue(look.sameAs(nudgedBack));
        assertFalse(look.sameAs(taller));
        assertFalse(look.sameAs(look.withSkin("dark")));
        assertFalse(look.sameAs(look.withBathwear("robe")));
    }

    @Test
    void anUndressedNpcUsesTheGamesDefaultSkin() {
        assertFalse(NpcAppearance.DEFAULT.dressed());
        assertTrue(NpcAppearance.DEFAULT.withSkin("tan").dressed());
    }

    @Test
    void slidersStayWithinTheirRanges() {
        NpcAppearance wild = new NpcAppearance(9.0f, 0.1f, "light", "brown", "short_brown", "tunic",
                false, true, 50.0f, Sex.FEMALE, "a_wetsuit");

        assertEquals(NpcAppearance.MAX_HEIGHT, wild.height());
        assertEquals(NpcAppearance.MIN_BUILD, wild.build());
        assertEquals(NpcAppearance.MAX_CHEST, wild.chestSize());
    }

    /** A part this build does not ship is dropped, not trusted: the client may be any version, or hostile. */
    @Test
    void unknownPartsAreRefused() {
        NpcAppearance odd = NpcAppearance.DEFAULT.withSkin("../../../etc/passwd").withHair("no_such_hair");

        assertEquals("", odd.skin());
        assertEquals("", odd.hair());
        assertEquals("", odd.withBathwear("no_such_wetsuit").bathwear());
    }

    @Test
    void survivesBeingSavedWithTheWorld() {
        NpcAppearance look = new NpcAppearance(1.05f, 1.1f, "tan", "green", "long_black", "dress",
                true, true, 1.2f, Sex.FEMALE, "robe");
        CompoundTag saved = look.save();

        assertEquals(NpcAppearance.VERSION, saved.getInt("version"));
        assertEquals(look, NpcAppearance.load(saved));
    }

    @Test
    void crossesTheNetworkIntact() {
        NpcAppearance look = new NpcAppearance(0.9f, 1.2f, "dark", "blue", "bun_red", "overalls",
                false, false, 1.0f, Sex.MALE, "robe");
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        NpcAppearance.write(buffer, look);

        assertEquals(look, NpcAppearance.read(buffer));
    }

    @Test
    void theChestIsOnByDefaultOnlyForFemaleNpcs() {
        assertTrue(NpcAppearance.DEFAULT.withSex(Sex.FEMALE).chest());
        assertFalse(NpcAppearance.DEFAULT.withSex(Sex.MALE).chest());
        assertFalse(NpcAppearance.DEFAULT.withSex(Sex.FEMALE).withChest(false).chest(),
                "a default, not a rule: it can be switched off");
    }

    /** Hair over the clothes, so long hair falls over a dress (ADR 032 §2). */
    @Test
    void layersStackSkinThenEyesThenClothesThenHair() {
        NpcAppearance look = new NpcAppearance(1f, 1f, "tan", "green", "long_black", "dress",
                false, true, 1f, Sex.FEMALE, "");

        assertEquals(List.of("skin/tan", "eyes/green", "clothes/dress", "hair/long_black"),
                look.layers(Occasion.EVERYDAY));
    }

    /** In the bath the towel is worn instead of the clothes, never nothing, unless other bath wear was chosen. */
    @Test
    void theTowelReplacesTheClothesInTheBath() {
        NpcAppearance look = new NpcAppearance(1f, 1f, "tan", "", "bun_red", "tunic",
                false, false, 1f, Sex.MALE, "");

        assertEquals(List.of("skin/tan", "clothes/towel", "hair/bun_red"), look.layers(Occasion.BATHWEAR));
        assertEquals(List.of("skin/tan", "clothes/robe", "hair/bun_red"),
                look.withBathwear("robe").layers(Occasion.BATHWEAR));
    }

    /** An NPC saved before bath wear existed bathes in the towel, as it always did. */
    @Test
    void aLookSavedWithoutBathWearKeepsTheTowel() {
        CompoundTag old = NpcAppearance.DEFAULT.withSkin("tan").save();
        old.remove("Bathwear");

        assertEquals("", NpcAppearance.load(old).bathwear());
    }

    /** Bath wear is a drawn part like any other: uploaded before a save, and checked by the server. */
    @Test
    void drawnBathWearIsAmongTheLooksDrawnParts() {
        String drawn = PartPixels.idOf(new byte[PartPixels.BYTES]);
        assertEquals(List.of(drawn), AppearanceParts.drawn(NpcAppearance.DEFAULT.withBathwear(drawn)));
    }

    /** What a broken or hostile client might send. */
    @Test
    void hostileNumbersAndOrdinalsAreTamed() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeFloat(Float.NaN);
        buffer.writeFloat(Float.POSITIVE_INFINITY);
        buffer.writeUtf("");
        buffer.writeUtf("");
        buffer.writeBoolean(false);
        buffer.writeBoolean(true);
        buffer.writeFloat(Float.NEGATIVE_INFINITY);
        buffer.writeVarInt(99);
        for (Occasion occasion : Occasion.values()) {
            boolean bath = occasion == Occasion.BATHWEAR;
            buffer.writeBoolean(bath);
            if (bath) {
                for (OutfitSlot slot : OutfitSlot.values()) {
                    // A built-in name in a slot that has none, and a path where a part should be.
                    buffer.writeUtf(slot == OutfitSlot.FULL ? "../../towel" : slot == OutfitSlot.HAT ? "dress" : "");
                }
            }
        }

        NpcAppearance read = NpcAppearance.read(buffer);

        assertEquals(1.0f, read.height());
        assertEquals(NpcAppearance.MAX_BUILD, read.build());
        assertEquals(NpcAppearance.MIN_CHEST, read.chestSize());
        assertEquals(Sex.UNSPECIFIED, read.sex());
        assertEquals(Outfit.EMPTY, read.outfits().get(Occasion.BATHWEAR));
        assertEquals("", read.bathwear());
    }

    @Test
    void anOverlongPartNameIsRefusedOnTheWire() {
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeFloat(1f);
        buffer.writeFloat(1f);
        buffer.writeUtf("x".repeat(500));

        org.junit.jupiter.api.Assertions.assertThrows(RuntimeException.class, () -> NpcAppearance.read(buffer));
    }

    /** Two blocks is where doors and one-by-two tunnels stop fitting. */
    @Test
    void theTallestNpcStillFitsThroughADoor() {
        org.junit.jupiter.api.Assertions.assertTrue(1.8f * NpcAppearance.MAX_HEIGHT < 2.0f);
    }

    /** A drawn part (ADR 018) is named by its pixels; anything shaped otherwise is dropped. */
    @Test
    void drawnPartsAreKeptAndMalformedNamesDropped() {
        String drawn = PartPixels.idOf(new byte[PartPixels.BYTES]);

        assertEquals(drawn, NpcAppearance.DEFAULT.withSkin(drawn).skin());
        assertEquals("", NpcAppearance.DEFAULT.withSkin("c:nothex").skin());
        assertEquals(List.of("skin/" + drawn), NpcAppearance.DEFAULT.withSkin(drawn).layers(Occasion.EVERYDAY));
    }

    @Test
    void aDrawnPartNameFitsOnTheWire() {
        String drawn = PartPixels.idOf(new byte[PartPixels.BYTES]);
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        NpcAppearance.write(buffer, NpcAppearance.DEFAULT.withSkin(drawn).withHair(drawn));

        assertEquals(drawn, NpcAppearance.read(buffer).hair());
    }

    // ADR 032: outfits per occasion.

    private static final String TOP = PartPixels.idOf(filled(1));
    private static final String JEANS = PartPixels.idOf(filled(2));
    private static final String BOOTS = PartPixels.idOf(filled(3));
    private static final String PIN = PartPixels.idOf(filled(4));
    private static final String CAP = PartPixels.idOf(filled(5));

    private static byte[] filled(int value) {
        byte[] pixels = new byte[PartPixels.BYTES];
        pixels[0] = (byte) value;
        pixels[3] = (byte) 255;
        return pixels;
    }

    private static NpcAppearance mia() {
        Outfit everyday = Outfit.EMPTY.with(OutfitSlot.HAIR, "long_black").with(OutfitSlot.TOP, TOP)
                .with(OutfitSlot.BOTTOM, JEANS).with(OutfitSlot.SHOES, BOOTS).with(OutfitSlot.HAT, CAP)
                .with(OutfitSlot.ACCESSORY_2, PIN);
        Outfit pyjamas = Outfit.EMPTY.with(OutfitSlot.FULL, "robe").with(OutfitSlot.HAIR, Outfit.AS_EVERYDAY);
        return NpcAppearance.DEFAULT.withSkin("tan").withEyes("green")
                .withOutfit(Occasion.EVERYDAY, everyday).withOutfit(Occasion.SLEEPWEAR, pyjamas)
                .withOutfit(Occasion.SWIMWEAR, Outfit.EMPTY);
    }

    /** Accessories over everything, the hat over the hair, and a full outfit instead of top and bottom. */
    @Test
    void slotsStackInTheirOrderWithAccessoriesOnTop() {
        assertEquals(List.of("skin/tan", "eyes/green", "bottom/" + JEANS, "shoes/" + BOOTS, "top/" + TOP,
                "hair/long_black", "hat/" + CAP, "accessory/" + PIN), mia().layers(Occasion.EVERYDAY));
        assertEquals(List.of("skin/tan", "eyes/green", "clothes/robe", "hair/long_black"),
                mia().layers(Occasion.SLEEPWEAR), "the robe instead of top, bottom and shoes; hair as everyday");
        NpcAppearance dressOverJeans = mia().withClothes("dress");
        assertEquals(List.of("skin/tan", "eyes/green", "shoes/" + BOOTS, "clothes/dress", "hair/long_black",
                "hat/" + CAP, "accessory/" + PIN), dressOverJeans.layers(Occasion.EVERYDAY));
    }

    /** An occasion she has no outfit for: Sleepwear is Everyday, the bath the towel, swimming underclothes. */
    @Test
    void occasionsWithoutAnOutfitFallBack() {
        NpcAppearance everydayOnly = mia().withOutfit(Occasion.SLEEPWEAR, null).withOutfit(Occasion.SWIMWEAR, null);

        assertEquals(everydayOnly.worn(Occasion.EVERYDAY), everydayOnly.worn(Occasion.SLEEPWEAR));
        assertEquals(List.of("skin/tan", "eyes/green", "clothes/towel", "hair/long_black"),
                everydayOnly.layers(Occasion.BATHWEAR));
        assertEquals(List.of("skin/tan", "eyes/green", "hair/long_black"), everydayOnly.layers(Occasion.SWIMWEAR));
        assertEquals(List.of("skin/tan", "eyes/green"), mia().layers(Occasion.SWIMWEAR),
                "an outfit set to nothing is nothing, not a fallback");
    }

    /** Everyday has nothing to be "as"; a built-in name in a slot that ships none is not trusted. */
    @Test
    void outfitsKeepOnlyWhatTheirSlotsCanHold() {
        Outfit odd = Outfit.EMPTY.with(OutfitSlot.HAIR, Outfit.AS_EVERYDAY).with(OutfitSlot.HAT, "dress")
                .with(OutfitSlot.FULL, "towel").with(OutfitSlot.TOP, "c:nothex");
        NpcAppearance look = NpcAppearance.DEFAULT.withOutfit(Occasion.EVERYDAY, odd);

        assertEquals(Outfit.EMPTY.with(OutfitSlot.FULL, "towel"), look.worn(Occasion.EVERYDAY));
        assertEquals(Outfit.AS_EVERYDAY, odd.get(OutfitSlot.HAIR), "kept in an outfit that may be worn elsewhere");
    }

    @Test
    void outfitsSurviveTheWorldAndTheWire() {
        NpcAppearance look = mia().withBathwear("robe");

        assertEquals(look, NpcAppearance.load(look.save()));
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        NpcAppearance.write(buffer, look);
        assertEquals(look, NpcAppearance.read(buffer));
        assertTrue(AppearanceParts.drawn(look).containsAll(List.of(TOP, JEANS, BOOTS, PIN, CAP)));
    }

    /** A look saved before outfits: clothes become Everyday's full outfit, bath wear Bathwear's. */
    @Test
    void aVersionOneLookBecomesOutfits() throws Exception {
        CompoundTag v1 = net.minecraft.nbt.TagParser.parseTag("{version: 1, Height: 0.9f, Skin: \"tan\", "
                + "Eyes: \"blue\", Hair: \"bun_red\", Clothes: \"tunic\", Bathwear: \"robe\", Sex: \"FEMALE\"}");

        NpcAppearance look = NpcAppearance.load(v1);

        assertEquals(Outfit.EMPTY.with(OutfitSlot.HAIR, "bun_red").with(OutfitSlot.FULL, "tunic"),
                look.worn(Occasion.EVERYDAY));
        assertEquals(List.of("skin/tan", "eyes/blue", "clothes/robe", "hair/bun_red"), look.layers(Occasion.BATHWEAR));
        assertEquals(0.9f, look.height());
    }

    /** An older build can only show a newer look: it gets version 1's fields to show her by. */
    @Test
    void aVersionTwoLookKeepsVersionOneFieldsForOlderBuilds() {
        CompoundTag tag = mia().withBathwear("robe").save();

        assertEquals(2, tag.getInt("version"));
        assertEquals("long_black", tag.getString("Hair"));
        assertEquals(TOP, tag.getString("Clothes"), "her top, as she has no full outfit");
        assertEquals("robe", tag.getString("Bathwear"));
    }

    /** Frozen: a look in the format that brought outfits must load forever (AGENTS.md). */
    @Test
    void theOutfitsFormatStillLoads() throws Exception {
        CompoundTag fixture;
        try (var stream = NpcAppearanceTest.class.getResourceAsStream("/compat/npc_appearance_v2.snbt")) {
            fixture = net.minecraft.nbt.TagParser.parseTag(new String(stream.readAllBytes(),
                    java.nio.charset.StandardCharsets.UTF_8));
        }

        NpcAppearance look = NpcAppearance.load(fixture);

        assertEquals("tan", look.skin());
        assertEquals("long_black", look.worn(Occasion.EVERYDAY).get(OutfitSlot.HAIR));
        assertEquals("robe", look.worn(Occasion.SLEEPWEAR).get(OutfitSlot.FULL));
        assertEquals("long_black", look.worn(Occasion.SLEEPWEAR).get(OutfitSlot.HAIR));
        assertFalse(look.outfits().containsKey(Occasion.BATHWEAR));
        assertEquals(Outfit.EMPTY, look.outfits().get(Occasion.SWIMWEAR));
    }

    /** A bath is never without something on: bath wear with nothing on the body is the towel (ADR 017). */
    @Test
    void aBathOutfitWithNothingOnTheBodyIsTheTowel() {
        NpcAppearance look = mia().withOutfit(Occasion.BATHWEAR, Outfit.EMPTY.with(OutfitSlot.HAIR, "bun_red"));

        assertEquals(List.of("skin/tan", "eyes/green", "clothes/towel", "hair/bun_red"), look.layers(Occasion.BATHWEAR));
        assertEquals("", look.bathwear(), "the screen's towel");
        NpcAppearance asEveryday = mia().withOutfit(Occasion.BATHWEAR,
                Outfit.EMPTY.with(OutfitSlot.FULL, Outfit.AS_EVERYDAY));
        assertEquals("", asEveryday.bathwear(), "what she wears, never the \"as everyday\" mark");
    }

    /** Robe, then back to the towel: the same look as before, so Close has nothing to ask about. */
    @Test
    void backToTheTowelIsTheLookItWas() {
        NpcAppearance look = mia();

        assertTrue(look.sameAs(look.withBathwear("robe").withBathwear("")));
        assertEquals(look, look.withBathwear("robe").withBathwear(""));
    }
}
