package dev.lohrel.plasticmemories.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.npc.HomeContents;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/**
 * Which item and how many the player asked for (ADR 025), read on the client from what her home holds:
 * only an item that is there, in the area its kind belongs to.
 */
final class ItemOrdersTest {
    /** The client's game, as far as these tests need it. */
    private static final ItemOrders.Catalogue GAME = new ItemOrders.Catalogue() {
        @Override
        public List<String> names(String itemId) {
            return switch (itemId) {
                case "minecraft:apple" -> List.of("Maçã", "Apple");
                case "minecraft:bread" -> List.of("Pão", "Bread");
                case "minecraft:iron_ingot" -> List.of("Barra de Ferro", "Iron Ingot");
                case "minecraft:iron_pickaxe" -> List.of("Picareta de Ferro", "Iron Pickaxe");
                case "minecraft:iron_chestplate" -> List.of("Peitoral de Ferro", "Iron Chestplate");
                default -> List.of();
            };
        }

        @Override
        public boolean single(String itemId) {
            return itemId.endsWith("pickaxe") || itemId.endsWith("chestplate");
        }

        @Override
        public HomeArea area(String itemId) {
            return switch (itemId) {
                case "minecraft:apple", "minecraft:bread" -> HomeArea.KITCHEN;
                case "minecraft:iron_chestplate" -> HomeArea.BEDROOM;
                default -> HomeArea.STORAGE;
            };
        }
    };

    private static final HomeContents HOME = new HomeContents(HomeContents.Access.MEMBER,
            List.of(new HomeContents.Stack("minecraft:bread", 2)),
            Map.of(HomeArea.KITCHEN, List.of(new HomeContents.Stack("minecraft:apple", 20)),
                    HomeArea.STORAGE, List.of(new HomeContents.Stack("minecraft:iron_ingot", 30),
                            new HomeContents.Stack("minecraft:iron_pickaxe", 1),
                            // Kept in the wrong place: food is looked for in the kitchen only.
                            new HomeContents.Stack("minecraft:apple", 5)),
                    HomeArea.BEDROOM, List.of(new HomeContents.Stack("minecraft:iron_chestplate", 1))));

    @Test
    void anItemThereAndTheCountSaid() {
        Fetching fetching = ItemOrders.read(SkillId.FETCH_ITEM, "bring me 12 iron ingots", HOME, GAME).orElseThrow();

        assertEquals(Optional.of(new ItemOrder("minecraft:iron_ingot", 12)), fetching.order());
        assertEquals("Barra de Ferro", fetching.itemName(), "named in the player's language");
        assertEquals(Optional.of(HomeArea.STORAGE), fetching.area());
        assertEquals(12, fetching.asked());
    }

    /** No number: one tool, weapon or piece of armour; four of anything else. */
    @Test
    void withNoNumberOneToolOrFourOfAnythingElse() {
        assertEquals(1, ItemOrders.read(SkillId.FETCH_ITEM, "pega a picareta de ferro", HOME, GAME).orElseThrow().asked());
        assertEquals(4, ItemOrders.read(SkillId.FETCH_ITEM, "get me some iron ingots", HOME, GAME).orElseThrow().asked());
        assertEquals(Optional.of(HomeArea.BEDROOM),
                ItemOrders.read(SkillId.FETCH_ITEM, "bring my iron chestplate", HOME, GAME).orElseThrow().area());
    }

    /** Asked for food, she brings it from the kitchen (or her pack), whatever skill it was read as. */
    @Test
    void foodIsLookedForInTheKitchenOnly() {
        Fetching apples = ItemOrders.read(SkillId.GIVE_FOOD, "can you bring me 6 apples", HOME, GAME).orElseThrow();
        assertEquals(Optional.of(new ItemOrder("minecraft:apple", 6)), apples.order());
        assertEquals(Optional.of(HomeArea.KITCHEN), apples.area());

        Fetching bread = ItemOrders.read(SkillId.GIVE_FOOD, "give me 2 bread", HOME, GAME).orElseThrow();
        assertEquals(Optional.of(new ItemOrder("minecraft:bread", 2)), bread.order(), "what she carries counts");
    }

    /** "Bring me something to eat": any food, as many as said, else four, told as before. */
    @Test
    void foodWithNoItemNamedIsAnyFood() {
        Fetching any = ItemOrders.read(SkillId.GIVE_FOOD, "bring me something to eat", HOME, GAME).orElseThrow();
        assertEquals(Optional.empty(), any.order(), "sent as before: no detail");
        assertEquals("", any.detail());
        assertEquals(4, any.asked());

        Fetching twelve = ItemOrders.read(SkillId.GIVE_FOOD, "bring me 12 things to eat", HOME, GAME).orElseThrow();
        assertEquals("12", twelve.detail());
    }

    /** Nothing of what was asked is there: no item is guessed, and the server says why there is none. */
    @Test
    void nothingThereIsNoItem() {
        Fetching none = ItemOrders.read(SkillId.FETCH_ITEM, "bring me diamonds", HOME, GAME).orElseThrow();
        assertEquals("", none.detail());
        assertEquals("", none.itemName());
        assertTrue(none.area().isEmpty());

        HomeContents strangers = new HomeContents(HomeContents.Access.STRANGER, List.of(), Map.of());
        assertEquals("", ItemOrders.read(SkillId.FETCH_ITEM, "bring me iron", strangers, GAME).orElseThrow().detail());
    }

    @Test
    void anItemWhoseIdCannotTravelIsNotChosen() {
        String huge = "mod:" + "x".repeat(ItemOrder.MAX_ID_LENGTH);
        HomeContents home = new HomeContents(HomeContents.Access.MEMBER, List.of(new HomeContents.Stack(huge, 3)), Map.of());
        ItemOrders.Catalogue named = new ItemOrders.Catalogue() {
            @Override
            public List<String> names(String itemId) {
                return List.of("Moon Rock");
            }

            @Override
            public boolean single(String itemId) {
                return false;
            }

            @Override
            public HomeArea area(String itemId) {
                return HomeArea.STORAGE;
            }
        };
        assertEquals("", ItemOrders.read(SkillId.FETCH_ITEM, "bring the moon rock", home, named).orElseThrow().detail());
    }

    /** Whether the player said a number, so her reply never quotes one they did not. */
    @Test
    void whetherACountWasSaid() {
        assertTrue(ItemOrders.read(SkillId.FETCH_ITEM, "bring me 12 iron ingots", HOME, GAME).orElseThrow().countSaid());
        assertFalse(ItemOrders.read(SkillId.FETCH_ITEM, "bring me iron ingots", HOME, GAME).orElseThrow().countSaid());
    }

    @Test
    void otherSkillsFetchNothing() {
        assertTrue(ItemOrders.read(SkillId.SHARE_MEAL, "let's eat an apple", HOME, GAME).isEmpty());
        assertTrue(ItemOrders.read(SkillId.CHOP, "chop 12 logs", HOME, GAME).isEmpty());
    }
}
