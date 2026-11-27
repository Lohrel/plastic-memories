package dev.lohrel.plasticmemories.home;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

/** Which homes a player holding the deed is shown (improvement list item 1, 2026-11-27). */
final class HomeOutlinesTest {
    private static final String OVERWORLD = "minecraft:overworld";
    private final UUID owner = UUID.randomUUID();
    private final UUID member = UUID.randomUUID();
    private final UUID stranger = UUID.randomUUID();

    private Home home(int x, UUID by, String dimension) {
        return Home.create(UUID.randomUUID(), by, dimension, HomeBox.of(new BlockPos(x, 60, 0), new BlockPos(x + 10, 66, 10)))
                .withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(x + 1, 60, 1), new BlockPos(x + 4, 63, 4)));
    }

    @Test
    void theOwnerAndMembersSeeTheHomeWithItsAreas() {
        Home home = home(0, owner, OVERWORLD).withMember(member);

        List<HomeOutlines.Outline> seen = HomeOutlines.visibleTo(List.of(home), owner, false, OVERWORLD, BlockPos.ZERO);

        assertEquals(List.of(new HomeOutlines.Outline(home.id(), home.bounds(),
                Map.of(HomeArea.KITCHEN, home.boxes(HomeArea.KITCHEN)))), seen);
        assertEquals(1, HomeOutlines.visibleTo(List.of(home), member, false, OVERWORLD, BlockPos.ZERO).size());
    }

    @Test
    void aStrangerSeesNothingAnOperatorSeesHomesNearby() {
        Home near = home(0, owner, OVERWORLD);
        Home far = home(5_000, owner, OVERWORLD);

        assertTrue(HomeOutlines.visibleTo(List.of(near), stranger, false, OVERWORLD, BlockPos.ZERO).isEmpty());
        assertEquals(List.of(near.id()), HomeOutlines.visibleTo(List.of(near, far), stranger, true, OVERWORLD,
                BlockPos.ZERO).stream().map(HomeOutlines.Outline::homeId).toList());
    }

    @Test
    void onlyThisWorldsHomesNearestFirstAndBounded() {
        List<Home> homes = new ArrayList<>();
        for (int i = HomeOutlines.MAX_HOMES + 4; i > 0; i--) {
            homes.add(home(i * 20, owner, OVERWORLD));
        }
        homes.add(home(0, owner, "minecraft:the_nether"));

        List<HomeOutlines.Outline> seen = HomeOutlines.visibleTo(homes, owner, false, OVERWORLD, BlockPos.ZERO);

        assertEquals(HomeOutlines.MAX_HOMES, seen.size());
        assertEquals(new BlockPos(20, 60, 0), seen.get(0).bounds().min(), "the nearest comes first");
    }
}
