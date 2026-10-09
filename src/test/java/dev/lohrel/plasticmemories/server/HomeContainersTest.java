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
    private final BlockPos her = new BlockPos(100, 64, 100);

    @Test
    void withAHomeSheLooksInTheAreaWhereThatKindIsKept() {
        List<HomeBox> kitchen = HomeContainers.places(Optional.of(home), OVERWORLD, her, HomeArea.KITCHEN);

        assertEquals(home.boxes(HomeArea.KITCHEN), kitchen);
        assertTrue(HomeContainers.within(kitchen, new BlockPos(2, 61, 2)));
        assertFalse(HomeContainers.within(kitchen, new BlockPos(12, 61, 12)), "food is looked for in the kitchen only");
        assertFalse(HomeContainers.within(kitchen, new BlockPos(7, 61, 7)), "in the home but in no area");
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
