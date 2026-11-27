package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.Shortfall;
import dev.lohrel.plasticmemories.network.SkillResultCode;

/**
 * Decides how a fetch begins (ADR 025, 027): bring what she carries, look for the rest where such things
 * are kept, or say why not. Pure: the task counts, this decides.
 */
final class GiveFoodStartPlanner {
    private GiveFoodStartPlanner() {
    }

    /**
     * @param asked      how many she was asked for
     * @param carried    how many of them she carries and may hand to this player
     * @param containers how many containers there are where she looks
     * @param permitted  how many of those the asking player may open
     * @param usable     how many of those she can open now: nothing in the way
     * @param there      how many of the things those hold
     * @param room       how many more of them she can carry
     * @param noneThere  the failure when there are none anywhere
     * @param noPlace    the failure when there is no container where she looks: none, or the area unmarked
     */
    static Plan resolve(int asked, int carried, int containers, int permitted, int usable, int there, int room,
                        SkillResultCode noneThere, SkillResultCode noPlace) {
        if (carried >= asked) {
            return Plan.deliver(asked);
        }
        SkillResultCode missing = containers == 0 ? noPlace
                : permitted == 0 ? SkillResultCode.CONTAINERS_PROTECTED
                : usable == 0 ? SkillResultCode.CONTAINERS_BLOCKED
                : there == 0 ? noneThere
                : room <= 0 ? SkillResultCode.NPC_INVENTORY_FULL
                : null;
        if (missing != null) {
            // What she has is brought; with nothing, the reason she has none. Only a full pack says why she
            // brings what she carries: the rest are reasons there is none to add, not counts of what is there.
            Shortfall why = missing == SkillResultCode.NPC_INVENTORY_FULL ? Shortfall.CAN_CARRY : Shortfall.NONE;
            return carried > 0 ? Plan.deliver(carried, why) : Plan.failed(missing);
        }
        int bringing = Math.min(asked, carried + Math.min(there, room));
        return Plan.search(bringing, shortfall(asked, bringing, carried, containers, permitted, usable, there, room));
    }

    /**
     * Why fewer than asked (play, 2026-11-27: told only "you can bring only 3", she sounded stingy). All
     * there is only when every chest was open to her: a protected or blocked one may hold more.
     */
    private static Shortfall shortfall(int asked, int bringing, int carried, int containers, int permitted, int usable,
                                       int there, int room) {
        if (bringing >= asked) {
            return Shortfall.NONE;
        }
        if (there > room) {
            return Shortfall.CAN_CARRY;
        }
        if (permitted < containers || usable < permitted) {
            return Shortfall.NONE;
        }
        return carried > 0 ? Shortfall.ALL_THERE_IS : Shortfall.ONLY_THERE;
    }

    record Plan(Result result, int amount, SkillResultCode failure, Shortfall shortfall) {
        static Plan deliver(int amount) {
            return deliver(amount, Shortfall.NONE);
        }

        static Plan deliver(int amount, Shortfall shortfall) {
            return new Plan(Result.DELIVER_NPC_FOOD, amount, null, shortfall);
        }

        static Plan search(int amount) {
            return search(amount, Shortfall.NONE);
        }

        static Plan search(int amount, Shortfall shortfall) {
            return new Plan(Result.SEARCH_CONTAINERS, amount, null, shortfall);
        }

        static Plan failed(SkillResultCode failure) {
            return new Plan(Result.FAILED, 0, failure, Shortfall.NONE);
        }
    }

    enum Result {
        DELIVER_NPC_FOOD,
        SEARCH_CONTAINERS,
        FAILED
    }
}
