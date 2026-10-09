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
                case "minecraft:diamond" -> List.of("Diamante", "Diamond");
                case "minecraft:diamond_sword" -> List.of("Espada de Diamante", "Diamond Sword");
                case "minecraft:chest" -> List.of("Baú", "Chest");
                case "minecraft:cooked_cod" -> List.of("Bacalhau Cozido", "Cooked Cod");
                case "minecraft:cod" -> List.of("Bacalhau Cru", "Cod");
                case "minecraft:barrel" -> List.of("Barril", "Barrel");
                case "minecraft:light" -> List.of("Luz", "Light");
                case "minecraft:iron_sword" -> List.of("Espada de Ferro", "Iron Sword");
                case "minecraft:golden_apple" -> List.of("Maçã Dourada", "Golden Apple");
                case "minecraft:chest_minecart" -> List.of("Carrinho com Baú", "Minecart with Chest");
                case "minecraft:honey_bottle" -> List.of("Garrafa de Mel", "Honey Bottle");
                case "minecraft:music_disc_13" -> List.of("Disco de Música", "music disc 13");
                case "minecraft:bucket" -> List.of("Balde", "Bucket");
                case "minecraft:dark_oak_planks" -> List.of("Tábuas de Carvalho Escuro", "dark oak planks");
                default -> List.of();
            };
        }

        @Override
        public List<String> everyItem() {
            return List.of("minecraft:apple", "minecraft:bread", "minecraft:iron_ingot", "minecraft:iron_pickaxe",
                    "minecraft:iron_chestplate", "minecraft:diamond", "minecraft:diamond_sword", "minecraft:chest",
                    "minecraft:cooked_cod", "minecraft:cod", "minecraft:barrel", "minecraft:light",
                    "minecraft:iron_sword", "minecraft:golden_apple", "minecraft:chest_minecart",
                    "minecraft:honey_bottle", "minecraft:music_disc_13", "minecraft:bucket", "minecraft:dark_oak_planks");
        }

        @Override
        public boolean place(String itemId) {
            return itemId.equals("minecraft:chest") || itemId.equals("minecraft:barrel");
        }

        @Override
        public boolean single(String itemId) {
            return itemId.endsWith("pickaxe") || itemId.endsWith("chestplate") || itemId.endsWith("sword");
        }

        @Override
        public HomeArea area(String itemId) {
            return switch (itemId) {
                case "minecraft:apple", "minecraft:bread", "minecraft:cooked_cod", "minecraft:cod",
                        "minecraft:golden_apple" -> HomeArea.KITCHEN;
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

    /**
     * An item named in full is looked for even when she was not told it is there (a stranger asking, no
     * home, a list cut short): the server finds it or she says plainly it was not there.
     */
    @Test
    void anItemNamedInFullIsLookedFor() {
        HomeContents strangers = new HomeContents(HomeContents.Access.STRANGER, List.of(), Map.of());
        assertEquals(Optional.of(new ItemOrder("minecraft:diamond", 3)),
                ItemOrders.read(SkillId.FETCH_ITEM, "bring me 3 diamonds", strangers, GAME).orElseThrow().order());
        assertEquals(Optional.of(new ItemOrder("minecraft:diamond", 4)),
                ItemOrders.read(SkillId.FETCH_ITEM, "bring me diamonds", HOME, GAME).orElseThrow().order(),
                "not among what she was told of, named all the same");
        assertEquals(Optional.of(new ItemOrder("minecraft:diamond_sword", 1)),
                ItemOrders.read(SkillId.FETCH_ITEM, "get my diamond sword", strangers, GAME).orElseThrow().order(),
                "the fullest name: a sword, not a diamond");
        assertEquals(Optional.of(HomeArea.KITCHEN),
                ItemOrders.read(SkillId.GIVE_FOOD, "bring me the cooked cod", strangers, GAME).orElseThrow().area());
    }

    /** "From the chest" says where, not what; part of a name names nothing; two names fit, none is guessed. */
    @Test
    void onlyAThingSaidInFullIsNamed() {
        HomeContents homeless = new HomeContents(HomeContents.Access.NO_HOME, List.of(), Map.of());
        assertEquals(Optional.of(new ItemOrder("minecraft:diamond", 4)),
                ItemOrders.read(SkillId.FETCH_ITEM, "bring me the diamonds from the chest", homeless, GAME).orElseThrow().order());
        assertEquals("", ItemOrders.read(SkillId.FETCH_ITEM, "bring me some iron", homeless, GAME).orElseThrow().detail());
        assertEquals("", ItemOrders.read(SkillId.FETCH_ITEM, "bring me something", homeless, GAME).orElseThrow().detail());
        Fetching none = ItemOrders.read(SkillId.FETCH_ITEM, "bring me cod or diamonds", homeless, GAME).orElseThrow();
        assertEquals("", none.detail(), "two things named: which one is the player's to say");
        assertEquals("", none.itemName());
        assertTrue(none.area().isEmpty());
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

            @Override
            public List<String> everyItem() {
                return List.of(huge);
            }

            @Override
            public boolean place(String itemId) {
                return false;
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

    /**
     * Review, 2026-10-09: a place is where once anything else is named, even in part, and a word that names
     * an item ("light") wins nothing unless that item accounts for every item word said.
     */
    @Test
    void aPlaceIsWhereAndAStrayWordNamesNothing() {
        HomeContents homeless = new HomeContents(HomeContents.Access.NO_HOME, List.of(), Map.of());
        assertEquals(Optional.of(new ItemOrder("minecraft:iron_ingot", 4)),
                ItemOrders.read(SkillId.FETCH_ITEM, "bring me some iron from the chest", HOME, GAME).orElseThrow().order());
        assertEquals(Optional.of(new ItemOrder("minecraft:iron_pickaxe", 1)),
                ItemOrders.read(SkillId.FETCH_ITEM, "get the pickaxe out of the barrel", HOME, GAME).orElseThrow().order());
        assertEquals(Optional.of(new ItemOrder("minecraft:iron_ingot", 4)),
                ItemOrders.read(SkillId.FETCH_ITEM, "light the way and bring me iron", HOME, GAME).orElseThrow().order());
        assertEquals("", ItemOrders.read(SkillId.FETCH_ITEM, "bring me some iron from the chest", homeless, GAME)
                .orElseThrow().detail());
        assertEquals(Optional.of(new ItemOrder("minecraft:chest", 4)),
                ItemOrders.read(SkillId.FETCH_ITEM, "bring me a chest", homeless, GAME).orElseThrow().order(),
                "a chest alone is the thing asked for");
    }

    /**
     * Review, round three: numbers and stray words that are part of other items' names do not stand in the
     * way of a name said in full (in a modpack nearly every word is). Known limit: with nothing of her own
     * to go by, a word that is a whole item's name ("light the way") is taken for that item.
     */
    @Test
    void strayWordsAndNumbersDoNotStandInTheWay() {
        HomeContents strangers = new HomeContents(HomeContents.Access.STRANGER, List.of(), Map.of());
        assertEquals(Optional.of(new ItemOrder("minecraft:diamond", 13)),
                ItemOrders.read(SkillId.FETCH_ITEM, "bring me 13 diamonds", strangers, GAME).orElseThrow().order());
        assertEquals(Optional.of(new ItemOrder("minecraft:diamond", 4)),
                ItemOrders.read(SkillId.FETCH_ITEM, "get me some diamonds, honey", strangers, GAME).orElseThrow().order());
        assertEquals(Optional.of(new ItemOrder("minecraft:iron_ingot", 4)),
                ItemOrders.read(SkillId.FETCH_ITEM, "iron ingots, it is dark out here", strangers, GAME).orElseThrow().order());
        assertEquals(Optional.of(new ItemOrder("minecraft:iron_ingot", 4)),
                ItemOrders.read(SkillId.FETCH_ITEM, "iron ingots to make a bucket", strangers, GAME).orElseThrow().order());
    }

    /** Review, round four: a shorter name she was not told of never replaces a longer one she knows of. */
    @Test
    void aShorterNameNeverReplacesOneSheKnows() {
        ItemOrders.Catalogue game = new ItemCatalogue(List.of(
                new ItemCatalogue.Item("minecraft:stone", List.of("Pedra", "Stone"), false, HomeArea.STORAGE, false),
                new ItemCatalogue.Item("minecraft:stone_pickaxe", List.of("Picareta de Pedra", "Stone Pickaxe"), true,
                        HomeArea.STORAGE, false)));
        HomeContents home = new HomeContents(HomeContents.Access.MEMBER, List.of(),
                Map.of(HomeArea.STORAGE, List.of(new HomeContents.Stack("minecraft:stone_pickaxe", 1))));
        assertEquals(Optional.of(new ItemOrder("minecraft:stone_pickaxe", 1)),
                ItemOrders.read(SkillId.FETCH_ITEM, "bring me my stone pick", home, game).orElseThrow().order());
    }

    /** A fuller name said wins over a shorter one she was told of, when it holds the words that matched. */
    @Test
    void aFullerNameSaidWins() {
        assertEquals(Optional.of(new ItemOrder("minecraft:golden_apple", 4)),
                ItemOrders.read(SkillId.GIVE_FOOD, "a golden apple please", HOME, GAME).orElseThrow().order());
        assertEquals(Optional.of(new ItemOrder("minecraft:iron_sword", 1)),
                ItemOrders.read(SkillId.FETCH_ITEM, "bring me the iron sword", HOME, GAME).orElseThrow().order());
    }

    @Test
    void otherSkillsFetchNothing() {
        assertTrue(ItemOrders.read(SkillId.SHARE_MEAL, "let's eat an apple", HOME, GAME).isEmpty());
        assertTrue(ItemOrders.read(SkillId.CHOP, "chop 12 logs", HOME, GAME).isEmpty());
    }
}
