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

    @Test
    void workOnlyEndsWhenThePlayerSaysSo() {
        assertEquals(Action.REFUSE, TaskHandover.of(SkillId.HUG, Running.WORK, true));
        assertEquals(Action.CANCEL_FIRST, TaskHandover.of(SkillId.STOP, Running.WORK, true));
        assertEquals(Action.CANCEL_FIRST, TaskHandover.of(SkillId.WAIT, Running.WORK, true));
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
