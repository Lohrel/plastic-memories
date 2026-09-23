package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.SkillResultCode;

/** Either a task that is now running, or the reason it never started. */
record TaskStartResult(NpcTask task, SkillResultCode failure) {
    static TaskStartResult started(NpcTask task) {
        return new TaskStartResult(task, null);
    }

    static TaskStartResult failed(SkillResultCode failure) {
        return new TaskStartResult(null, failure);
    }

    boolean started() {
        return task != null;
    }
}
