package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;

/**
 * Decides how a fetch begins (ADR 021, 025): bring what she carries, look in her home's area for the
 * rest, or say why not. Pure: the task counts, this decides.
 */
final class GiveFoodStartPlanner {
    private GiveFoodStartPlanner() {
    }

    /**
     * @param asked      how many she was asked for
     * @param carried    how many of them she carries
     * @param home       whether she has a home
     * @param member     whether the player belongs to it
     * @param containers how many containers she may open in the area
     * @param there      how many of them those hold
     * @param room       how many more of them she can carry
     * @param noneThere  the failure when there are none anywhere
     * @param homesOnly  whether what she carries of it may be her home's (an item taken from a member's
     *                   chest and not yet handed over): then, with a home, only its people may ask for it.
     *                   Food she carries she shares with anyone.
     */
    static Plan resolve(int asked, int carried, boolean home, boolean member, int containers, int there, int room,
                        SkillResultCode noneThere, boolean homesOnly) {
        if (homesOnly && home && !member) {
            return Plan.failed(SkillResultCode.NOT_A_MEMBER);
        }
        if (carried >= asked) {
            return Plan.deliver(asked);
        }
        SkillResultCode missing = !home ? SkillResultCode.NO_HOME
                : !member ? SkillResultCode.NOT_A_MEMBER
                : containers == 0 ? SkillResultCode.NO_CONTAINER
                : there == 0 ? noneThere
                : room <= 0 ? SkillResultCode.NPC_INVENTORY_FULL
                : null;
        if (missing != null) {
            // What she has is brought; with nothing, the reason she has none.
            return carried > 0 ? Plan.deliver(carried) : Plan.failed(missing);
        }
        return Plan.search(Math.min(asked, carried + Math.min(there, room)));
    }

    record Plan(Result result, int amount, SkillResultCode failure) {
        static Plan deliver(int amount) {
            return new Plan(Result.DELIVER_NPC_FOOD, amount, null);
        }

        static Plan search(int amount) {
            return new Plan(Result.SEARCH_CONTAINERS, amount, null);
        }

        static Plan failed(SkillResultCode failure) {
            return new Plan(Result.FAILED, 0, failure);
        }
    }

    enum Result {
        DELIVER_NPC_FOOD,
        SEARCH_CONTAINERS,
        FAILED
    }
}
