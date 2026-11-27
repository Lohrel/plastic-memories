package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.Shortfall;
import dev.lohrel.plasticmemories.network.SkillResultCode;

/**
 * Either a task that is now running, or the reason it never started.
 *
 * @param amount    for a fetch (ADR 025), how many she sets off to bring; else 0
 * @param shortfall for a fetch, why that is fewer than asked, when it is
 */
record TaskStartResult(NpcTask task, SkillResultCode failure, int amount, Shortfall shortfall) {
    static TaskStartResult started(NpcTask task) {
        return started(task, 0);
    }

    static TaskStartResult started(NpcTask task, int amount) {
        return started(task, amount, Shortfall.NONE);
    }

    static TaskStartResult started(NpcTask task, int amount, Shortfall shortfall) {
        return new TaskStartResult(task, null, amount, shortfall);
    }

    static TaskStartResult failed(SkillResultCode failure) {
        return new TaskStartResult(null, failure, 0, Shortfall.NONE);
    }

    boolean started() {
        return task != null;
    }
}
