package dev.lohrel.plasticmemories.server;

import java.util.UUID;

/** A running NPC skill. Ticked on the server thread by {@link ServerSkillTasks}. */
interface NpcTask {
    /** Advances one server tick. Returns true when the task is finished and should be removed. */
    boolean tick();

    boolean belongsTo(UUID playerId);

    /** Stops because the player said so, and tells them it stopped. */
    void cancel();

    /**
     * Stops without sending a result: the server is stopping, the player has gone, or the NPC has
     * been asked for something else and whatever starts next will speak for itself.
     */
    void abortQuietly();

    /**
     * Whether this is company rather than work: walking with the player, waiting for them, a hug.
     * Either gives way to what the same player asks next (ADR 022); company quietly, while work
     * cut short by "stop" or "wait" still reports that it ended.
     */
    default boolean yields() {
        return false;
    }

    /**
     * Whether she runs on her way now (ADR 033 §1). She walks unless the player said to hurry; a task
     * that keeps pace with the player answers for itself.
     *
     * @param hurried whether the line that asked for it said to hurry
     */
    default boolean runs(boolean hurried) {
        return hurried;
    }
}