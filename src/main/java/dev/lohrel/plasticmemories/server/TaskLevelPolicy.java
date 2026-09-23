package dev.lohrel.plasticmemories.server;

/** a task is cancelled if the player or NPC changes dimension. Takes Object so it can be unit-tested. */
final class TaskLevelPolicy {
    private TaskLevelPolicy() {
    }

    static boolean remainsInOrigin(Object originLevel, Object playerLevel, Object npcLevel) {
        return playerLevel == originLevel && npcLevel == originLevel;
    }
}
