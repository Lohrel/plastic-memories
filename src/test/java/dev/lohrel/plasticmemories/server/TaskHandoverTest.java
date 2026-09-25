package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lohrel.plasticmemories.server.TaskHandover.Action;
import dev.lohrel.plasticmemories.server.TaskHandover.Running;
import dev.lohrel.plasticmemories.skill.SkillId;
import org.junit.jupiter.api.Test;

final class TaskHandoverTest {
    @Test
    void nobodyEndsAnotherPlayersTask() {
        for (SkillId skill : SkillId.implemented()) {
            Action action = TaskHandover.of(skill, Running.SOMEONE_ELSES, true);
            if (skill.glance()) {
                assertEquals(Action.GLANCE, action, "anyone may get a glance");
            } else {
                assertEquals(Action.REFUSE, action, skill + " must not take someone else's NPC");
            }
        }
    }

    @Test
    void companyGivesWayToAnythingElse() {
        assertEquals(Action.REPLACE, TaskHandover.of(SkillId.HUG, Running.COMPANY, true));
        assertEquals(Action.REPLACE, TaskHandover.of(SkillId.COOK, Running.COMPANY, true));
        assertEquals(Action.REPLACE, TaskHandover.of(SkillId.WAIT, Running.COMPANY, true),
                "following, then told to wait: one message, not 'stops following' and 'goes to wait'");
    }

    @Test
    void anNpcGivenAJobMeanwhileIsNotTakenFromIt() {
        assertEquals(Action.REFUSE, TaskHandover.of(SkillId.HUG, Running.COMPANY, false));
    }

    /**
     * Work done for a player ends when that player asks for something else (ADR 022): chopping for
     * you, told "follow me", she follows. The new task starts first; the work is dropped only if it does.
     */
    @Test
    void workGivesWayToTheSamePlayersNextRequest() {
        assertEquals(Action.REPLACE, TaskHandover.of(SkillId.FOLLOW, Running.WORK, true));
        assertEquals(Action.REPLACE, TaskHandover.of(SkillId.CHOP, Running.WORK, true));
        assertEquals(Action.REPLACE, TaskHandover.of(SkillId.HUG, Running.WORK, true));
        assertEquals(Action.CANCEL_FIRST, TaskHandover.of(SkillId.STOP, Running.WORK, true));
        assertEquals(Action.CANCEL_FIRST, TaskHandover.of(SkillId.WAIT, Running.WORK, true));
    }

    /**
     * "How are you?" or a wave, asked while she works or walks with you, is said in passing: she
     * turns to answer and carries on, rather than dropping the axe for it.
     */
    @Test
    void whatIsSaidInPassingTakesHerFromNothing() {
        for (Running running : new Running[] {Running.WORK, Running.COMPANY}) {
            assertEquals(Action.GLANCE, TaskHandover.of(SkillId.SHOW_MOOD, running, true));
            assertEquals(Action.GLANCE, TaskHandover.of(SkillId.WAVE, running, true));
        }
        assertEquals(Action.START, TaskHandover.of(SkillId.SHOW_MOOD, Running.NOTHING, true));
    }

    @Test
    void lookingAtThePlayerNeverTakesTheNpcAway() {
        assertEquals(Action.START, TaskHandover.of(SkillId.FACE_PLAYER, Running.NOTHING, true));
        assertEquals(Action.GLANCE, TaskHandover.of(SkillId.FACE_PLAYER, Running.WORK, true));
        assertEquals(Action.GLANCE, TaskHandover.of(SkillId.FACE_PLAYER, Running.COMPANY, true));
        assertEquals(Action.GLANCE, TaskHandover.of(SkillId.FACE_PLAYER, Running.NOTHING, false),
                "an NPC at its own job turns round, it does not walk over");
    }

    @Test
    void pointingSomethingOutIsOnlyAGlanceForABusyNpc() {
        assertEquals(Action.START, TaskHandover.of(SkillId.LOOK_THERE, Running.NOTHING, true));
        assertEquals(Action.GLANCE, TaskHandover.of(SkillId.LOOK_THERE, Running.COMPANY, true),
                "following, told to look at something: she looks, and keeps following");
    }

    @Test
    void waitingNeedsAFreeNpc() {
        assertEquals(Action.REFUSE, TaskHandover.of(SkillId.WAIT, Running.NOTHING, false));
        assertEquals(Action.START, TaskHandover.of(SkillId.STOP, Running.NOTHING, false),
                "stop is always answerable");
    }
}
