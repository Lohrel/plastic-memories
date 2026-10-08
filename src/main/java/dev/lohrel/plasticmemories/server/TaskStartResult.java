package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;

/**
 * Either a task that is now running, or the reason it never started.
 *
 * @param amount for a fetch (ADR 025), how many she sets off to bring; else 0
 */
record TaskStartResult(NpcTask task, SkillResultCode failure, int amount) {
    static TaskStartResult started(NpcTask task) {
        return started(task, 0);
    }

    static TaskStartResult started(NpcTask task, int amount) {
        return new TaskStartResult(task, null, amount);
    }

    static TaskStartResult failed(SkillResultCode failure) {
        return new TaskStartResult(null, failure, 0);
    }

    boolean started() {
        return task != null;
    }
}
