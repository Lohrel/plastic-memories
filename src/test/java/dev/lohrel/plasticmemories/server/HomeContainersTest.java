package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.home.Home;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.home.HomeBox;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

final class HomeContainersTest {
    private static final String OVERWORLD = "minecraft:overworld";
    private final UUID owner = UUID.randomUUID();
    private final Home home = Home.create(UUID.randomUUID(), owner, OVERWORLD,
                    HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(20, 70, 20)))
            .withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(4, 63, 4)))
            .withArea(HomeArea.STORAGE, HomeBox.of(new BlockPos(10, 60, 10), new BlockPos(14, 63, 14)));

    @Test
    void sheOpensOnlyWhatIsInTheRightAreaOfHerHome() {
        assertTrue(HomeContainers.allowed(Optional.of(home), OVERWORLD, new BlockPos(2, 61, 2), HomeArea.KITCHEN, owner, false));
        assertFalse(HomeContainers.allowed(Optional.of(home), OVERWORLD, new BlockPos(12, 61, 12), HomeArea.KITCHEN, owner, false),
                "food is looked for in the kitchen only");
        assertFalse(HomeContainers.allowed(Optional.of(home), OVERWORLD, new BlockPos(7, 61, 7), HomeArea.KITCHEN, owner, false),
                "in the home but in no area");
        assertFalse(HomeContainers.allowed(Optional.of(home), OVERWORLD, new BlockPos(30, 61, 30), HomeArea.KITCHEN, owner, false));
    }

    @Test
    void withNoHomeSheOpensNothing() {
        assertFalse(HomeContainers.allowed(Optional.empty(), OVERWORLD, new BlockPos(2, 61, 2), HomeArea.KITCHEN, owner, false));
    }

    @Test
    void aHomeInAnotherDimensionIsNotHere() {
        assertFalse(HomeContainers.allowed(Optional.of(home), "minecraft:the_nether", new BlockPos(2, 61, 2), HomeArea.KITCHEN, owner, false));
    }

    /** Her home's things are for the people of the home: a stranger asking gets none of them. */
    @Test
    void onlyThoseWhoBelongToTheHomeHaveHerUseIt() {
        BlockPos kitchen = new BlockPos(2, 61, 2);
        UUID member = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        Home shared = home.withMember(member);
        assertTrue(HomeContainers.allowed(Optional.of(shared), OVERWORLD, kitchen, HomeArea.KITCHEN, member, false));
        assertFalse(HomeContainers.allowed(Optional.of(shared), OVERWORLD, kitchen, HomeArea.KITCHEN, stranger, false));
        assertTrue(HomeContainers.allowed(Optional.of(shared), OVERWORLD, kitchen, HomeArea.KITCHEN, stranger, true),
                "an operator may");
    }
}
