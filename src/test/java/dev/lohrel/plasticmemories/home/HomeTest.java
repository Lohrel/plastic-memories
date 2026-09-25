package dev.lohrel.plasticmemories.home;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

final class HomeTest {
    private final UUID owner = UUID.randomUUID();
    private final Home home = Home.create(UUID.randomUUID(), owner, "minecraft:overworld",
            HomeBox.of(new BlockPos(10, 60, 10), new BlockPos(0, 70, 0)));

    @Test
    void aBoxIsTheSameWhicheverCornersAreClickedFirst() {
        HomeBox box = HomeBox.of(new BlockPos(5, 64, -3), new BlockPos(-2, 60, 4));
        assertEquals(new BlockPos(-2, 60, -3), box.min());
        assertEquals(new BlockPos(5, 64, 4), box.max());
        assertTrue(box.contains(new BlockPos(5, 64, 4)));
        assertFalse(box.contains(new BlockPos(6, 64, 4)));
    }

    @Test
    void aHomeHasALimitedSize() {
        assertThrows(IllegalArgumentException.class, () -> Home.create(UUID.randomUUID(), owner, "minecraft:overworld",
                HomeBox.of(new BlockPos(0, 0, 0), new BlockPos(HomeBox.MAX_HORIZONTAL, 10, 10))));
        assertThrows(IllegalArgumentException.class, () -> Home.create(UUID.randomUUID(), owner, "minecraft:overworld",
                HomeBox.of(new BlockPos(0, 0, 0), new BlockPos(10, HomeBox.MAX_VERTICAL, 10))));
    }

    @Test
    void anAreaLiesInsideItsHomeAndTellsWhereAChestIs() {
        Home marked = home.withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(3, 63, 3)))
                .withArea(HomeArea.STORAGE, HomeBox.of(new BlockPos(5, 60, 5), new BlockPos(8, 63, 8)));
        assertEquals(Optional.of(HomeArea.KITCHEN), marked.areaAt(new BlockPos(1, 61, 2)));
        assertEquals(Optional.of(HomeArea.STORAGE), marked.areaAt(new BlockPos(6, 60, 6)));
        assertEquals(Optional.empty(), marked.areaAt(new BlockPos(4, 60, 4)));
        assertTrue(marked.contains(new BlockPos(4, 60, 4)));
        assertThrows(IllegalArgumentException.class,
                () -> home.withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(9, 60, 9), new BlockPos(12, 62, 12))));
    }

    @Test
    void areasDoNotOverlapSoAChestHasOneArea() {
        Home marked = home.withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(3, 63, 3)));
        assertThrows(IllegalArgumentException.class,
                () -> marked.withArea(HomeArea.STORAGE, HomeBox.of(new BlockPos(3, 60, 3), new BlockPos(6, 63, 6))));
    }

    @Test
    void anAreaCanBeClearedAndMarkedAgain() {
        Home marked = home.withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(3, 63, 3)));
        Home cleared = marked.withoutArea(HomeArea.KITCHEN);
        assertEquals(Optional.empty(), cleared.areaAt(new BlockPos(1, 61, 1)));
    }

    @Test
    void theOwnerAndItsMembersBelongToIt() {
        UUID friend = UUID.randomUUID();
        Home shared = home.withMember(friend);
        assertTrue(shared.belongs(owner));
        assertTrue(shared.belongs(friend));
        assertFalse(shared.belongs(UUID.randomUUID()));
        assertFalse(shared.withoutMember(friend).belongs(friend));
    }
}
