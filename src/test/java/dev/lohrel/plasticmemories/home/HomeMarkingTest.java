package dev.lohrel.plasticmemories.home;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

final class HomeMarkingTest {
    private static final String OVERWORLD = "minecraft:overworld";
    private final UUID owner = UUID.randomUUID();
    private final UUID newId = UUID.randomUUID();

    private HomeMarking.Result markHome(HomeMarking.State state) {
        HomeMarking.Result first = HomeMarking.click(state, new BlockPos(0, 60, 0), OVERWORLD, owner, false, Optional.empty(), List.of(), newId);
        return HomeMarking.click(first.state(), new BlockPos(12, 70, 12), OVERWORLD, owner, false, Optional.empty(), List.of(), newId);
    }

    @Test
    void twoCornersMakeAHomeOwnedByWhoeverMarkedIt() {
        HomeMarking.Result result = markHome(HomeMarking.State.EMPTY);

        Home home = result.changed().orElseThrow();
        assertEquals(owner, home.owner());
        assertEquals(HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(12, 70, 12)), home.bounds());
        assertEquals(Optional.of(newId), result.state().homeId());
        assertEquals(Optional.empty(), result.state().corner());
    }

    /** Play, 2026-11-27: two floor clicks made a home one block tall; the chests on the floor were above it. */
    @Test
    void aBoxOneBlockTallIsMarkedWithAWarning() {
        HomeMarking.Result first = HomeMarking.click(HomeMarking.State.EMPTY, new BlockPos(0, 60, 0), OVERWORLD, owner,
                false, Optional.empty(), List.of(), newId);
        HomeMarking.Result flat = HomeMarking.click(first.state(), new BlockPos(12, 60, 12), OVERWORLD, owner, false,
                Optional.empty(), List.of(), newId);

        assertTrue(flat.changed().isPresent());
        assertTrue(flat.message().contains("one block tall") && flat.message().contains("ceiling"), flat.message());
        assertFalse(markHome(HomeMarking.State.EMPTY).message().contains("one block tall"));
    }

    /** The home from play was flat: a kitchen marked floor to ceiling cannot fit, and the refusal says why. */
    @Test
    void anAreaRefusedByAFlatHomeSaysToMarkTheHomeAgain() {
        HomeMarking.Result first = HomeMarking.click(HomeMarking.State.EMPTY, new BlockPos(0, 60, 0), OVERWORLD, owner,
                false, Optional.empty(), List.of(), newId);
        Home flat = HomeMarking.click(first.state(), new BlockPos(12, 60, 12), OVERWORLD, owner, false,
                Optional.empty(), List.of(), newId).changed().orElseThrow();
        HomeMarking.State kitchen = new HomeMarking.State(Optional.of(flat.id()), HomeMarking.Target.KITCHEN,
                Optional.of(new BlockPos(1, 60, 1)), Optional.of(OVERWORLD));

        HomeMarking.Result refused = HomeMarking.click(kitchen, new BlockPos(4, 63, 4), OVERWORLD, owner, false,
                Optional.of(flat), List.of(), newId);

        assertTrue(refused.changed().isEmpty());
        assertTrue(refused.message().contains("one block tall") && refused.message().contains("Marking the home"),
                refused.message());
    }

    @Test
    void theNextTargetIsAnAreaOfThatHome() {
        Home home = markHome(HomeMarking.State.EMPTY).changed().orElseThrow();
        HomeMarking.State kitchen = HomeMarking.cycle(new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.HOME,
                Optional.empty(), Optional.empty())).state();
        assertEquals(HomeMarking.Target.KITCHEN, kitchen.target());

        HomeMarking.Result first = HomeMarking.click(kitchen, new BlockPos(1, 60, 1), OVERWORLD, owner, false, Optional.of(home), List.of(), newId);
        HomeMarking.Result second = HomeMarking.click(first.state(), new BlockPos(4, 63, 4), OVERWORLD, owner, false, Optional.of(home), List.of(), newId);

        assertEquals(Optional.of(HomeArea.KITCHEN), second.changed().orElseThrow().areaAt(new BlockPos(2, 61, 2)));
    }

    @Test
    void onlyItsOwnerOrAnOperatorChangesAHome() {
        Home home = markHome(HomeMarking.State.EMPTY).changed().orElseThrow();
        HomeMarking.State kitchen = new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.KITCHEN,
                Optional.of(new BlockPos(1, 60, 1)), Optional.of(OVERWORLD));
        UUID stranger = UUID.randomUUID();

        HomeMarking.Result refused = HomeMarking.click(kitchen, new BlockPos(4, 63, 4), OVERWORLD, stranger, false, Optional.of(home), List.of(), newId);
        HomeMarking.Result operator = HomeMarking.click(kitchen, new BlockPos(4, 63, 4), OVERWORLD, stranger, true, Optional.of(home), List.of(), newId);

        assertEquals(Optional.empty(), refused.changed());
        assertTrue(operator.changed().isPresent());
    }

    @Test
    void anAreaOutsideTheHomeIsRefusedWithAReason() {
        Home home = markHome(HomeMarking.State.EMPTY).changed().orElseThrow();
        HomeMarking.State kitchen = new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.KITCHEN,
                Optional.of(new BlockPos(10, 60, 10)), Optional.of(OVERWORLD));

        HomeMarking.Result result = HomeMarking.click(kitchen, new BlockPos(20, 63, 20), OVERWORLD, owner, false, Optional.of(home), List.of(), newId);

        assertEquals(Optional.empty(), result.changed());
        assertTrue(result.message().contains("inside"), result.message());
        assertEquals(Optional.empty(), result.state().corner(), "a refused box starts over");
    }

    @Test
    void anAreaNeedsAHomeFirst() {
        HomeMarking.State kitchen = new HomeMarking.State(Optional.empty(), HomeMarking.Target.KITCHEN,
                Optional.of(new BlockPos(1, 60, 1)), Optional.of(OVERWORLD));

        HomeMarking.Result result = HomeMarking.click(kitchen, new BlockPos(4, 63, 4), OVERWORLD, owner, false, Optional.empty(), List.of(), newId);

        assertEquals(Optional.empty(), result.changed());
    }

    @Test
    void cornersInTwoDimensionsDoNotMakeABox() {
        HomeMarking.Result first = HomeMarking.click(HomeMarking.State.EMPTY, new BlockPos(0, 60, 0), OVERWORLD, owner, false,
                Optional.empty(), List.of(), newId);
        HomeMarking.Result second = HomeMarking.click(first.state(), new BlockPos(5, 60, 5), "minecraft:the_nether", owner, false,
                Optional.empty(), List.of(), newId);

        assertEquals(Optional.empty(), second.changed());
    }

    @Test
    void clearingTheAreaAtABlock() {
        Home home = markHome(HomeMarking.State.EMPTY).changed().orElseThrow()
                .withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(1, 60, 1), new BlockPos(4, 63, 4)));

        HomeMarking.State storage = new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.STORAGE,
                Optional.empty(), Optional.empty());

        HomeMarking.Result result = HomeMarking.clearAt(storage, new BlockPos(2, 61, 2), OVERWORLD, owner, false, home, 0L);

        assertEquals(Optional.empty(), result.changed().orElseThrow().areaAt(new BlockPos(2, 61, 2)));
        assertEquals(HomeMarking.Target.STORAGE, result.state().target(), "what the deed marks stays as it was");
    }

    /**
     * Play, 2026-11-28: an area is the air in a room, and a click lands on a floor, wall or ceiling just
     * outside it. The block on the side clicked from, inside the room, says which area was meant.
     */
    @Test
    void anAreaIsClearedFromItsFloorWallsAndCeiling() {
        // As in play: the home starts above the floor, and the kitchen is the air of one room.
        Home home = Home.create(newId, owner, OVERWORLD, HomeBox.of(new BlockPos(0, 61, 0), new BlockPos(12, 70, 12)))
                .withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(1, 61, 1), new BlockPos(4, 62, 4)));
        HomeMarking.State bound = new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.HOME,
                Optional.empty(), Optional.empty());
        BlockPos[][] clicks = {
                {new BlockPos(2, 60, 2), new BlockPos(2, 61, 2)},  // the floor, below the home itself
                {new BlockPos(0, 61, 2), new BlockPos(1, 61, 2)},  // a wall, from inside the kitchen
                {new BlockPos(2, 63, 2), new BlockPos(2, 62, 2)},  // the ceiling above it
        };
        for (BlockPos[] click : clicks) {
            HomeMarking.Result result = HomeMarking.clearAt(bound, click[0], click[1], OVERWORLD, owner, false, home, 0L);

            assertEquals(List.of(), result.changed().orElseThrow().boxes(HomeArea.KITCHEN), "clicked " + click[0]);
            assertEquals(0L, result.state().confirmUntil(), "a near miss must not ask to delete the home");
        }
    }

    @Test
    void aWallOfARoomWithNoAreaStillAsksBeforeDeletingTheHome() {
        Home home = Home.create(newId, owner, OVERWORLD, HomeBox.of(new BlockPos(0, 61, 0), new BlockPos(12, 70, 12)))
                .withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(1, 61, 1), new BlockPos(4, 62, 4)));
        HomeMarking.State bound = new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.HOME,
                Optional.empty(), Optional.empty());

        HomeMarking.Result result = HomeMarking.clearAt(bound, new BlockPos(12, 61, 8), new BlockPos(11, 61, 8),
                OVERWORLD, owner, false, home, 1000L);

        assertEquals(Optional.empty(), result.changed());
        assertEquals(1000L + HomeMarking.CONFIRM_TICKS, result.state().confirmUntil());
    }

    /** A fresh deed clicked on its home's floor, with the home starting above the floor, finds that home. */
    @Test
    void aFreshDeedOnTheFloorBelowItsHomeMarksThatHome() {
        Home home = Home.create(newId, owner, OVERWORLD, HomeBox.of(new BlockPos(0, 61, 0), new BlockPos(12, 70, 12)));

        HomeMarking.Result result = HomeMarking.click(HomeMarking.State.EMPTY, new BlockPos(5, 60, 5),
                new BlockPos(5, 61, 5), OVERWORLD, owner, false, Optional.empty(), List.of(home), UUID.randomUUID());

        assertEquals(Optional.of(home.id()), result.state().homeId());
    }

    /** Clicked from the garden, the outer wall is no reason to start deleting the home. */
    @Test
    void aClickFromOutsideTheHomeNeverAsksToDeleteIt() {
        Home home = Home.create(newId, owner, OVERWORLD, HomeBox.of(new BlockPos(0, 61, 0), new BlockPos(12, 70, 12)));
        HomeMarking.State bound = new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.HOME,
                Optional.empty(), Optional.empty());

        HomeMarking.Result result = HomeMarking.clearAt(bound, new BlockPos(0, 65, 5), new BlockPos(-1, 65, 5),
                OVERWORLD, owner, false, home, 1000L);

        assertEquals(0L, result.state().confirmUntil());
        assertTrue(result.message().contains("inside"), result.message());
    }

    /** A hallway floor clicked from inside: in the home, in no area. It asks, and says why. */
    @Test
    void aClickInNoAreaSaysSoWhenItAsksToDeleteTheHome() {
        Home home = Home.create(newId, owner, OVERWORLD, HomeBox.of(new BlockPos(0, 61, 0), new BlockPos(12, 70, 12)))
                .withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(1, 61, 1), new BlockPos(4, 62, 4)));
        HomeMarking.State bound = new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.HOME,
                Optional.empty(), Optional.empty());

        HomeMarking.Result result = HomeMarking.clearAt(bound, new BlockPos(9, 60, 9), new BlockPos(9, 61, 9),
                OVERWORLD, owner, false, home, 1000L);

        assertEquals(1000L + HomeMarking.CONFIRM_TICKS, result.state().confirmUntil());
        assertTrue(result.message().contains("in no area"), result.message());
    }

    /** The clicked block in one area, the side clicked from in another: the side clicked from is meant. */
    @Test
    void theAreaClickedFromWinsOverTheBlockClicked() {
        Home home = Home.create(newId, owner, OVERWORLD, HomeBox.of(new BlockPos(0, 61, 0), new BlockPos(12, 70, 12)))
                .withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(1, 61, 1), new BlockPos(4, 62, 4)))
                .withArea(HomeArea.STORAGE, HomeBox.of(new BlockPos(5, 61, 1), new BlockPos(8, 62, 4)));
        HomeMarking.State bound = new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.HOME,
                Optional.empty(), Optional.empty());

        Home after = HomeMarking.clearAt(bound, new BlockPos(4, 61, 2), new BlockPos(5, 61, 2), OVERWORLD, owner,
                false, home, 0L).changed().orElseThrow();

        assertEquals(List.of(), after.boxes(HomeArea.STORAGE));
        assertEquals(1, after.boxes(HomeArea.KITCHEN).size());
    }

    @Test
    void aHomeMayNotOverlapAnother() {
        Home neighbours = Home.create(UUID.randomUUID(), UUID.randomUUID(), OVERWORLD,
                HomeBox.of(new BlockPos(10, 60, 10), new BlockPos(20, 70, 20)));
        HomeMarking.State corner = new HomeMarking.State(Optional.empty(), HomeMarking.Target.HOME,
                Optional.of(new BlockPos(0, 60, 0)), Optional.of(OVERWORLD));

        HomeMarking.Result result = HomeMarking.click(corner, new BlockPos(12, 70, 12), OVERWORLD, owner, false,
                Optional.empty(), List.of(neighbours), newId);

        assertEquals(Optional.empty(), result.changed());
        assertTrue(result.message().contains("overlaps"), result.message());
    }

    @Test
    void aPlayerHasAtMostSoManyHomes() {
        List<Home> mine = java.util.stream.IntStream.range(0, HomeMarking.MAX_HOMES_PER_OWNER)
                .mapToObj(i -> Home.create(UUID.randomUUID(), owner, OVERWORLD,
                        HomeBox.of(new BlockPos(100 * i, 60, 500), new BlockPos(100 * i + 5, 65, 505))))
                .toList();
        HomeMarking.State corner = new HomeMarking.State(Optional.empty(), HomeMarking.Target.HOME,
                Optional.of(new BlockPos(0, 60, 0)), Optional.of(OVERWORLD));

        HomeMarking.Result result = HomeMarking.click(corner, new BlockPos(5, 65, 5), OVERWORLD, owner, false,
                Optional.empty(), mine, newId);

        assertEquals(Optional.empty(), result.changed());
    }

    @Test
    void aFreshDeedClickedInsideYourHomeMarksThatHome() {
        Home home = markHome(HomeMarking.State.EMPTY).changed().orElseThrow();

        HomeMarking.Result result = HomeMarking.click(HomeMarking.State.EMPTY, new BlockPos(5, 65, 5), OVERWORLD, owner, false,
                Optional.empty(), List.of(home), newId);

        assertEquals(Optional.of(home.id()), result.state().homeId());
        assertEquals(Optional.empty(), result.state().corner(), "no corner started: the deed was bound");
        HomeMarking.Result stranger = HomeMarking.click(HomeMarking.State.EMPTY, new BlockPos(5, 65, 5), OVERWORLD,
                UUID.randomUUID(), false, Optional.empty(), List.of(home), newId);
        assertEquals(Optional.empty(), stranger.state().homeId(), "someone else's home is not taken over");
    }

    @Test
    void deletingAHomeTakesTwoSneakClicksInsideItOutsideAnyArea() {
        Home home = markHome(HomeMarking.State.EMPTY).changed().orElseThrow();
        HomeMarking.State bound = new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.HOME,
                Optional.empty(), Optional.empty());

        HomeMarking.Result first = HomeMarking.clearAt(bound, new BlockPos(5, 65, 5), OVERWORLD, owner, false, home, 1000L);
        assertEquals(Optional.empty(), first.deleted());
        HomeMarking.Result second = HomeMarking.clearAt(first.state(), new BlockPos(5, 65, 5), OVERWORLD, owner, false, home, 1100L);

        assertEquals(Optional.of(home.id()), second.deleted());
        assertEquals(Optional.empty(), second.state().homeId());
    }

    @Test
    void aDeleteNotConfirmedSoonIsForgotten() {
        Home home = markHome(HomeMarking.State.EMPTY).changed().orElseThrow();
        HomeMarking.State bound = new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.HOME,
                Optional.empty(), Optional.empty());

        HomeMarking.Result armed = HomeMarking.clearAt(bound, new BlockPos(5, 65, 5), OVERWORLD, owner, false, home, 1000L);
        HomeMarking.Result late = HomeMarking.clearAt(armed.state(), new BlockPos(5, 65, 5), OVERWORLD, owner, false, home,
                1000L + HomeMarking.CONFIRM_TICKS + 1);
        assertEquals(Optional.empty(), late.deleted(), "too late: asked again");

        HomeMarking.Result cycled = HomeMarking.cycle(armed.state());
        HomeMarking.Result afterCycle = HomeMarking.clearAt(cycled.state(), new BlockPos(5, 65, 5), OVERWORLD, owner, false, home, 1010L);
        assertEquals(Optional.empty(), afterCycle.deleted(), "another action in between cancels it");
    }

    @Test
    void aSneakClickInAnotherDimensionChangesNothing() {
        Home home = markHome(HomeMarking.State.EMPTY).changed().orElseThrow()
                .withArea(HomeArea.KITCHEN, HomeBox.of(new BlockPos(1, 60, 1), new BlockPos(4, 63, 4)));
        HomeMarking.State bound = new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.HOME,
                Optional.empty(), Optional.empty());

        HomeMarking.Result result = HomeMarking.clearAt(bound, new BlockPos(2, 61, 2), "minecraft:the_nether", owner, false, home, 0L);

        assertEquals(Optional.empty(), result.changed());
        assertEquals(Optional.empty(), result.deleted());
    }

    @Test
    void movingAHomeMayCoverItsOwnOldPlaceButNotANeighbour() {
        Home home = markHome(HomeMarking.State.EMPTY).changed().orElseThrow();
        Home neighbours = Home.create(UUID.randomUUID(), UUID.randomUUID(), OVERWORLD,
                HomeBox.of(new BlockPos(30, 60, 30), new BlockPos(40, 70, 40)));
        HomeMarking.State moving = new HomeMarking.State(Optional.of(home.id()), HomeMarking.Target.HOME,
                Optional.of(new BlockPos(2, 60, 2)), Optional.of(OVERWORLD));

        HomeMarking.Result overOwn = HomeMarking.click(moving, new BlockPos(14, 70, 14), OVERWORLD, owner, false,
                Optional.of(home), List.of(home, neighbours), newId);
        HomeMarking.Result overNeighbour = HomeMarking.click(moving, new BlockPos(32, 70, 32), OVERWORLD, owner, false,
                Optional.of(home), List.of(home, neighbours), newId);

        assertTrue(overOwn.changed().isPresent());
        assertEquals(Optional.empty(), overNeighbour.changed());
    }

    @Test
    void homesInDifferentDimensionsDoNotOverlap() {
        Home nether = Home.create(UUID.randomUUID(), UUID.randomUUID(), "minecraft:the_nether",
                HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(12, 70, 12)));

        HomeMarking.Result result = HomeMarking.click(
                HomeMarking.click(HomeMarking.State.EMPTY, new BlockPos(0, 60, 0), OVERWORLD, owner, false,
                        Optional.empty(), List.of(nether), newId).state(),
                new BlockPos(12, 70, 12), OVERWORLD, owner, false, Optional.empty(), List.of(nether), newId);

        assertTrue(result.changed().isPresent());
    }

    @Test
    void anOperatorIsNotHeldToTheCap() {
        List<Home> theirs = java.util.stream.IntStream.range(0, HomeMarking.MAX_HOMES_PER_OWNER)
                .mapToObj(i -> Home.create(UUID.randomUUID(), owner, OVERWORLD,
                        HomeBox.of(new BlockPos(100 * i, 60, 500), new BlockPos(100 * i + 5, 65, 505))))
                .toList();
        HomeMarking.State corner = new HomeMarking.State(Optional.empty(), HomeMarking.Target.HOME,
                Optional.of(new BlockPos(0, 60, 0)), Optional.of(OVERWORLD));

        assertTrue(HomeMarking.click(corner, new BlockPos(5, 65, 5), OVERWORLD, owner, true, Optional.empty(), theirs, newId)
                .changed().isPresent());
    }

    /** A home with a bathroom from (2,60,2) to (5,63,5), bound to a deed set to mark the shower. */
    private Home withBathroom() {
        return Home.create(newId, owner, OVERWORLD, HomeBox.of(new BlockPos(0, 60, 0), new BlockPos(12, 70, 12)))
                .withArea(HomeArea.BATHROOM, HomeBox.of(new BlockPos(2, 60, 2), new BlockPos(5, 63, 5)));
    }

    private HomeMarking.State showerState() {
        return new HomeMarking.State(Optional.of(newId), HomeMarking.Target.SHOWER, Optional.empty(), Optional.empty());
    }

    /** ADR 034 §3: one click on the bathroom's floor marks where she stands, the block above it. */
    @Test
    void oneClickOnTheBathroomFloorMarksTheShower() {
        HomeMarking.Result marked = HomeMarking.click(showerState(), new BlockPos(3, 60, 3), OVERWORLD, owner, false,
                Optional.of(withBathroom()), List.of(withBathroom()), newId);
        assertEquals(Optional.of(new BlockPos(3, 61, 3)), marked.changed().orElseThrow().shower(), marked.message());
        assertEquals(HomeMarking.Target.SHOWER, marked.state().target(), "the deed stays on the shower");
    }

    @Test
    void aShowerOutsideTheBathroomIsRefused() {
        HomeMarking.Result refused = HomeMarking.click(showerState(), new BlockPos(9, 60, 9), OVERWORLD, owner, false,
                Optional.of(withBathroom()), List.of(withBathroom()), newId);
        assertTrue(refused.changed().isEmpty());
        assertTrue(refused.message().contains("inside the bathroom"), refused.message());
    }

    @Test
    void sneakClickingTheShowerClearsItAndClearingTheBathroomTakesItAlong() {
        Home showered = withBathroom().withShower(new BlockPos(3, 61, 3));
        HomeMarking.Result cleared = HomeMarking.clearAt(showerState(), new BlockPos(3, 60, 3), OVERWORLD, owner, false,
                showered, 0L);
        assertEquals(Optional.empty(), cleared.changed().orElseThrow().shower(), cleared.message());
        assertFalse(cleared.changed().orElseThrow().boxes(HomeArea.BATHROOM).isEmpty(), "the bathroom went too");
        assertEquals(Optional.empty(), showered.withoutArea(HomeArea.BATHROOM).shower());
    }

    @Test
    void cyclingAfterTheBathroomMarksTheShower() {
        HomeMarking.State bathroom = new HomeMarking.State(Optional.of(newId), HomeMarking.Target.BATHROOM,
                Optional.empty(), Optional.empty());
        HomeMarking.Result next = HomeMarking.cycle(bathroom);
        assertEquals(HomeMarking.Target.SHOWER, next.state().target());
        assertTrue(next.message().contains("floor"), next.message());
        assertEquals(HomeMarking.Target.HOME, HomeMarking.cycle(next.state()).state().target());
    }
}
