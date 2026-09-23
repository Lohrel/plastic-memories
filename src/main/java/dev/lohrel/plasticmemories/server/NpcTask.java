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
}