package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.home.Home;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.home.HomeBox;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/** Where she looks for a kind of thing (ADR 027 §2): her home organizes; it grants nothing. */
final class HomeContainersTest {
    private static final String OVERWORLD = "minecraft:overworld";
    private final UUID owner = UUID.randomUUID();
    private final Home home = Home.create(UUID.randomUUID(), owner, OVERWORLD,
                    HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(20, 70, 20)))
            .withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(4, 63, 4)))
            .withArea(HomeArea.STORAGE, HomeBox.of(new BlockPos(10, 60, 10), new BlockPos(14, 63, 14)));
    /** In the house, between its rooms. */
    private final BlockPos her = new BlockPos(7, 64, 7);

    @Test
    void withAHomeSheLooksInTheAreaWhereThatKindIsKept() {
        List<HomeBox> kitchen = HomeContainers.places(Optional.of(home), OVERWORLD, her, HomeArea.KITCHEN);

        assertEquals(home.boxes(HomeArea.KITCHEN), kitchen);
        assertTrue(HomeContainers.within(kitchen, new BlockPos(2, 61, 2)));
        assertFalse(HomeContainers.within(kitchen, new BlockPos(12, 61, 12)), "food is looked for in the kitchen only");
        assertFalse(HomeContainers.within(kitchen, new BlockPos(7, 61, 7)), "in the home but in no area");
    }

    /** Food: the kitchen, then anywhere in the house (ADR 025, amended 2026-11-30). Other things: their area. */
    @Test
    void foodIsLookedForInTheKitchenThenTheHouse() {
        List<HomeBox> food = HomeContainers.reach(Optional.of(home), OVERWORLD, her, HomeArea.KITCHEN);
        assertEquals(home.boxes(HomeArea.KITCHEN).get(0), food.get(0), "the kitchen first");
        assertTrue(HomeContainers.within(food, new BlockPos(12, 61, 12)), "a chest in the storage room");
        assertTrue(HomeContainers.within(food, new BlockPos(7, 61, 7)), "a chest in no room");
        assertFalse(HomeContainers.within(food, new BlockPos(30, 61, 30)), "outside the house");
        List<HomeBox> tools = HomeContainers.reach(Optional.of(home), OVERWORLD, her, HomeArea.STORAGE);
        assertFalse(HomeContainers.within(tools, new BlockPos(2, 61, 2)), "the rest are looked for in their area only");
    }

    /** Within 60 blocks of the house she goes home for things; farther, she looks around her. */
    @Test
    void farFromHomeSheLooksAroundHer() {
        assertTrue(HomeContainers.near(home, new BlockPos(80, 64, 10)), "60 blocks east of the outline");
        assertFalse(HomeContainers.near(home, new BlockPos(81, 64, 10)), "61 blocks east");
        BlockPos far = new BlockPos(100, 64, 100);
        List<HomeBox> places = HomeContainers.places(Optional.of(home), OVERWORLD, far, HomeArea.KITCHEN);
        assertTrue(HomeContainers.within(places, far.offset(HomeContainers.AROUND, 0, 0)));
        assertFalse(HomeContainers.within(places, new BlockPos(2, 61, 2)), "the far kitchen");
    }

    /** No home, or her home in another world: she looks in the containers around her, as a player would. */
    @Test
    void withNoHomeHereSheLooksAroundHer() {
        for (List<HomeBox> around : List.of(
                HomeContainers.places(Optional.empty(), OVERWORLD, her, HomeArea.KITCHEN),
                HomeContainers.places(Optional.of(home), "minecraft:the_nether", her, HomeArea.KITCHEN))) {
            assertTrue(HomeContainers.within(around, her.offset(HomeContainers.AROUND, 0, -HomeContainers.AROUND)));
            assertTrue(HomeContainers.within(around, her.offset(0, HomeContainers.AROUND_VERTICAL, 0)));
            assertFalse(HomeContainers.within(around, her.offset(HomeContainers.AROUND + 1, 0, 0)));
        }
    }

    /** A member or a stranger, she looks in the same places: whether a chest may be opened is the server's. */
    @Test
    void whoAsksDoesNotChangeWhereSheLooks() {
        Home shared = home.withMember(UUID.randomUUID());
        assertEquals(shared.boxes(HomeArea.STORAGE), HomeContainers.places(Optional.of(shared), OVERWORLD, her, HomeArea.STORAGE));
    }
}
