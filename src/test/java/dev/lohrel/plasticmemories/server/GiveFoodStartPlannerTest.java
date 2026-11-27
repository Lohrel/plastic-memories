package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lohrel.plasticmemories.network.Shortfall;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.server.GiveFoodStartPlanner.Plan;
import org.junit.jupiter.api.Test;

/** How a fetch begins (ADR 025, 027): what she carries, then the containers where such things are kept. */
final class GiveFoodStartPlannerTest {
    /** Every container there is usable: the asker may open it and nothing is in the way. */
    private static Plan plan(int asked, int carried, int containers, int usable, int there, int room) {
        return GiveFoodStartPlanner.resolve(asked, carried, containers, usable, usable, there, room, SkillResultCode.NO_ITEM,
                SkillResultCode.NO_CONTAINER);
    }

    /** Play, 2026-11-27: her home had no kitchen marked; "no chest" hid what to fix. */
    @Test
    void anUnmarkedAreaIsTheReasonThereIsNoChest() {
        assertEquals(Plan.failed(SkillResultCode.KITCHEN_NOT_MARKED), GiveFoodStartPlanner.resolve(3, 0, 0, 0, 0, 0, 0,
                SkillResultCode.NO_ITEM, SkillResultCode.KITCHEN_NOT_MARKED));
    }

    @Test
    void enoughOnHerIsBroughtStraightAway() {
        assertEquals(Plan.deliver(4), plan(4, 6, 0, 0, 0, 0));
    }

    @Test
    void theRestIsLookedFor() {
        assertEquals(Plan.search(12), plan(12, 2, 2, 2, 30, 500));
    }

    /** "There were only 8": fewer there than asked is how many she sets off to bring. */
    @Test
    void fewerThereThanAskedIsAllThereIs() {
        assertEquals(Plan.search(8, Shortfall.ALL_THERE_IS), plan(12, 2, 1, 1, 6, 500), "with what she carries");
        assertEquals(Plan.search(6, Shortfall.ONLY_THERE), plan(12, 0, 1, 1, 6, 500), "all of it in the chests");
    }

    /** A protected or blocked chest may hold more: "that is all there is" would not be known to be true. */
    @Test
    void fewerWithChestsSheCouldNotOpenClaimsNoReason() {
        assertEquals(Plan.search(7), GiveFoodStartPlanner.resolve(12, 0, 2, 1, 1, 7, 500, SkillResultCode.NO_ITEM,
                SkillResultCode.NO_CONTAINER), "one of two chests protected");
        assertEquals(Plan.search(7), GiveFoodStartPlanner.resolve(12, 0, 2, 2, 1, 7, 500, SkillResultCode.NO_ITEM,
                SkillResultCode.NO_CONTAINER), "one of two chests blocked");
    }

    @Test
    void noMoreThanSheCanCarry() {
        assertEquals(Plan.search(130, Shortfall.CAN_CARRY), plan(576, 2, 3, 3, 1000, 128));
        assertEquals(Plan.failed(SkillResultCode.NPC_INVENTORY_FULL), plan(4, 0, 1, 1, 10, 0));
        assertEquals(Plan.deliver(2, Shortfall.CAN_CARRY), plan(4, 2, 1, 1, 10, 0), "hands full: what she has");
    }

    /** No container where she looks, none the asker may open, none of it there: what she has, else why not. */
    @Test
    void whatSheHasOrWhyNot() {
        assertEquals(Plan.failed(SkillResultCode.NO_CONTAINER), plan(4, 0, 0, 0, 0, 500));
        assertEquals(Plan.failed(SkillResultCode.CONTAINERS_PROTECTED),
                GiveFoodStartPlanner.resolve(4, 0, 2, 0, 0, 0, 500, SkillResultCode.NO_ITEM, SkillResultCode.NO_CONTAINER));
        assertEquals(Plan.failed(SkillResultCode.CONTAINERS_BLOCKED),
                GiveFoodStartPlanner.resolve(4, 0, 2, 2, 0, 0, 500, SkillResultCode.NO_ITEM, SkillResultCode.NO_CONTAINER),
                "allowed, but a cat or a block sits on them: in the way, not protected");
        assertEquals(Plan.failed(SkillResultCode.NO_ITEM), plan(4, 0, 2, 2, 0, 500));
        // What she carries is brought; why there is no more is the failure's, not a count of what is there.
        assertEquals(Plan.deliver(1), plan(4, 1, 0, 0, 0, 500));
        assertEquals(Plan.deliver(1), plan(4, 1, 2, 0, 0, 500));
        assertEquals(Plan.deliver(1), plan(4, 1, 2, 2, 0, 500));
    }
}
