package dev.lohrel.plasticmemories.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

/** What the client asks her to bring (ADR 025): an item id and a count, nothing of the player's words. */
final class ItemOrderTest {
    @Test
    void anItemAndACountTravelAndComeBack() {
        ItemOrder order = new ItemOrder("minecraft:iron_ingot", 12);

        assertEquals("minecraft:iron_ingot 12", order.detail());
        assertEquals(Optional.of(order), ItemOrder.parse(order.detail()));
    }

    /** "Bring me 12 things to eat": a count with no item is any food. */
    @Test
    void aCountAloneIsAnyOfTheKind() {
        assertEquals("12", ItemOrder.any(12).detail());
        assertEquals(Optional.of(ItemOrder.any(12)), ItemOrder.parse("12"));
        assertEquals(Optional.of(new ItemOrder("othermod:magic_bean", 1)), ItemOrder.parse("othermod:magic_bean 1"));
    }

    /** The client may be any version, or hostile: one exact shape, or nothing. */
    @Test
    void anythingElseIsRefused() {
        for (String detail : new String[] {"", "0", "-3", "012", "minecraft:apple", "apple 4", "Minecraft:Apple 4",
                "minecraft:apple  4", " minecraft:apple 4", "minecraft:apple 4 ", "minecraft:apple 4 more",
                "minecraft:apple 0", "minecraft:apple four", "minecraft:apple 1e3", "minecraft:apple\n4",
                "minecraft:apple " + (ItemOrder.MAX_COUNT + 1)}) {
            assertEquals(Optional.empty(), ItemOrder.parse(detail), "accepted: " + detail);
        }
        assertEquals(ItemOrder.MAX_COUNT, ItemOrder.parse("minecraft:apple " + ItemOrder.MAX_COUNT).orElseThrow().count());
    }

    @Test
    void theDetailFitsThePacket() {
        String longest = "a".repeat(ItemOrder.MAX_ID_LENGTH - 2) + ":b " + ItemOrder.MAX_COUNT;
        assertEquals(Optional.of(longest), ItemOrder.parse(longest).map(ItemOrder::detail));
        assertEquals(Optional.empty(), ItemOrder.parse("a".repeat(ItemOrder.MAX_ID_LENGTH - 1) + ":b 1"));
        assertTrue(longest.length() <= dev.lohrel.plasticmemories.network.SkillRequestPayload.MAX_DETAIL_LENGTH);
    }

    /** An id the server sent that no order could carry is never made into one (it would not encode). */
    @Test
    void anIdThatCannotTravelIsNoOrder() {
        assertFalse(ItemOrder.fits("a".repeat(ItemOrder.MAX_ID_LENGTH) + ":b"));
        assertFalse(ItemOrder.fits("Minecraft:Apple"));
        assertTrue(ItemOrder.fits("minecraft:apple"));
        assertThrows(IllegalArgumentException.class, () -> new ItemOrder("a".repeat(200) + ":b", 1));
    }
}
