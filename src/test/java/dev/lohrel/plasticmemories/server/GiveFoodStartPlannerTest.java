package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.server.GiveFoodStartPlanner.Plan;
import org.junit.jupiter.api.Test;

/** How a fetch begins (ADR 021, 025): what she carries, then her home's area, or why not. */
final class GiveFoodStartPlannerTest {
    private static Plan plan(int asked, int carried, boolean home, boolean member, int containers, int there, int room) {
        return GiveFoodStartPlanner.resolve(asked, carried, home, member, containers, there, room, SkillResultCode.NO_ITEM,
                false);
    }

    @Test
    void enoughOnHerIsBroughtStraightAway() {
        assertEquals(Plan.deliver(4), plan(4, 6, false, false, 0, 0, 0));
    }

    /**
     * An item she carries may be her home's, taken from a member's chest and not yet handed over: only
     * the home's people may ask for it. Food she carries she shares with anyone, as always.
     */
    @Test
    void whatSheCarriesOfHerHomeIsOnlyForItsPeople() {
        assertEquals(Plan.failed(SkillResultCode.NOT_A_MEMBER), GiveFoodStartPlanner.resolve(
                4, 64, true, false, 1, 10, 500, SkillResultCode.NO_ITEM, true));
        assertEquals(Plan.deliver(4), GiveFoodStartPlanner.resolve(
                4, 64, false, false, 0, 0, 500, SkillResultCode.NO_ITEM, true), "no home: hers to give");
        assertEquals(Plan.deliver(4), plan(4, 6, true, false, 0, 0, 0), "food: shared");
    }

    @Test
    void theRestIsLookedForInHerHome() {
        assertEquals(Plan.search(12), plan(12, 2, true, true, 2, 30, 500));
    }

    /** "There were only 8": fewer there than asked is how many she sets off to bring. */
    @Test
    void fewerThereThanAskedIsAllThereIs() {
        assertEquals(Plan.search(8), plan(12, 2, true, true, 1, 6, 500));
    }

    @Test
    void noMoreThanSheCanCarry() {
        assertEquals(Plan.search(130), plan(576, 2, true, true, 3, 1000, 128));
        assertEquals(Plan.failed(SkillResultCode.NPC_INVENTORY_FULL), plan(4, 0, true, true, 1, 10, 0));
        assertEquals(Plan.deliver(2), plan(4, 2, true, true, 1, 10, 0), "hands full: what she has");
    }

    /** No home, not theirs, no chest, none there: she brings what she has, else says why. */
    @Test
    void withoutHerHomeWhatSheHasOrWhyNot() {
        assertEquals(Plan.failed(SkillResultCode.NO_HOME), plan(4, 0, false, false, 0, 0, 500));
        assertEquals(Plan.failed(SkillResultCode.NOT_A_MEMBER), plan(4, 0, true, false, 1, 10, 500));
        assertEquals(Plan.failed(SkillResultCode.NO_CONTAINER), plan(4, 0, true, true, 0, 0, 500));
        assertEquals(Plan.failed(SkillResultCode.NO_ITEM), plan(4, 0, true, true, 2, 0, 500));
        assertEquals(Plan.deliver(1), plan(4, 1, false, false, 0, 0, 500));
        assertEquals(Plan.deliver(1), plan(4, 1, true, true, 2, 0, 500));
    }
}
