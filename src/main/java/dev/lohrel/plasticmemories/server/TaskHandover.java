package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.skill.SkillId;

/**
 * What happens to whatever an NPC is already doing when a player asks for something new. Kept apart
 * from the task table so the rules can be read, and tested, in one place.
 */
final class TaskHandover {
    /** What the NPC is doing now, from the asking player's point of view. */
    enum Running {
        NOTHING,
        /** Keeping this player company: following, waiting, a hug, a bath. */
        COMPANY,
        /** Working for this player: cooking, chopping, fishing. */
        WORK,
        /** Doing something for somebody else. */
        SOMEONE_ELSES
    }

    enum Action {
        /** Nothing to hand over: start the new task. */
        START,
        /** Start the new task, and only if it starts, drop the old one without a word. */
        REPLACE,
        /** End the old task, telling the player it ended, then start the new one. */
        CANCEL_FIRST,
        /** Leave everything as it is and only turn to the player. */
        GLANCE,
        /** Leave everything as it is and refuse: the NPC is busy. */
        REFUSE
    }

    private TaskHandover() {
    }

    /**
     * @param available whether the NPC is free of its own day's work, such as a job it is doing
     */
    static Action of(SkillId asked, Running running, boolean available) {
        if (running == Running.SOMEONE_ELSES) {
            // Only the player who asked may end a task: a glance is the one thing anyone gets.
            return asked.glance() ? Action.GLANCE : Action.REFUSE;
        }
        return switch (asked) {
            // Stopping ends what this player asked for; with nothing to end, it is already done.
            case STOP -> running == Running.NOTHING ? Action.START : Action.CANCEL_FIRST;
            // A glance never takes an NPC away from anything, including its own work.
            case FACE_PLAYER, LOOK_THERE -> running == Running.NOTHING && available ? Action.START : Action.GLANCE;
            // Said in passing ("how are you?", a wave): she turns to answer, and carries on.
            case SHOW_MOOD, WAVE -> running == Running.NOTHING && available ? Action.START : Action.GLANCE;
            // Waiting takes the NPC for as long as the player likes, so it needs one that is free.
            case WAIT -> !available ? Action.REFUSE : switch (running) {
                case NOTHING -> Action.START;
                case COMPANY -> Action.REPLACE;
                case WORK -> Action.CANCEL_FIRST;
                case SOMEONE_ELSES -> Action.REFUSE;
            };
            default -> switch (running) {
                case NOTHING -> Action.START;
                // Keeping the player company, or working for them: whatever they ask next comes first
                // (ADR 022), unless the NPC has a job of its own to get back to.
                case COMPANY, WORK -> available ? Action.REPLACE : Action.REFUSE;
                // The request handler refuses these as busy before they get here; this is only
                // the last word if it ever does not.
                case SOMEONE_ELSES -> Action.REFUSE;
            };
        };
    }
}
