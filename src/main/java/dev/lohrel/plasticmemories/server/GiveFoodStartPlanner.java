package dev.lohrel.plasticmemories.server;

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
