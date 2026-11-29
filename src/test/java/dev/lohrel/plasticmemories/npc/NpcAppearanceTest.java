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

    @Test
    void layersStackSkinThenEyesThenHairThenClothes() {
        NpcAppearance look = new NpcAppearance(1f, 1f, "tan", "green", "long_black", "dress",
                false, true, 1f, Sex.FEMALE, "");

        assertEquals(List.of("skin/tan", "eyes/green", "hair/long_black", "clothes/dress"), look.layers(false));
    }

    /** In the bath the towel is worn instead of the clothes, never nothing, unless other bath wear was chosen. */
    @Test
    void theTowelReplacesTheClothesInTheBath() {
        NpcAppearance look = new NpcAppearance(1f, 1f, "tan", "", "bun_red", "tunic",
                false, false, 1f, Sex.MALE, "");

        assertEquals(List.of("skin/tan", "hair/bun_red", "clothes/towel"), look.layers(true));
        assertEquals(List.of("skin/tan", "hair/bun_red", "clothes/robe"), look.withBathwear("robe").layers(true));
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
        for (int part = 0; part < 4; part++) {
            buffer.writeUtf("");
        }
        buffer.writeBoolean(false);
        buffer.writeBoolean(true);
        buffer.writeFloat(Float.NEGATIVE_INFINITY);
        buffer.writeVarInt(99);
        buffer.writeUtf("../../towel");

        NpcAppearance read = NpcAppearance.read(buffer);

        assertEquals(1.0f, read.height());
        assertEquals(NpcAppearance.MAX_BUILD, read.build());
        assertEquals(NpcAppearance.MIN_CHEST, read.chestSize());
        assertEquals(Sex.UNSPECIFIED, read.sex());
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
        assertEquals(List.of("skin/" + drawn), NpcAppearance.DEFAULT.withSkin(drawn).layers(false));
    }

    @Test
    void aDrawnPartNameFitsOnTheWire() {
        String drawn = PartPixels.idOf(new byte[PartPixels.BYTES]);
        FriendlyByteBuf buffer = new FriendlyByteBuf(Unpooled.buffer());
        NpcAppearance.write(buffer, NpcAppearance.DEFAULT.withSkin(drawn).withHair(drawn));

        assertEquals(drawn, NpcAppearance.read(buffer).hair());
    }
}
