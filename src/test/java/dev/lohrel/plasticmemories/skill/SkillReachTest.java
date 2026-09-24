package dev.lohrel.plasticmemories.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

final class SkillReachTest {
    /** Being called along is heard from farther off than being given a job. */
    @Test
    void followReachesFartherThanTheRest() {
        assertEquals(64.0, SkillReach.of(SkillId.FOLLOW));
        assertEquals(32.0, SkillReach.of(SkillId.CHOP));
        assertEquals(SkillReach.of(SkillId.FOLLOW), SkillReach.LONGEST);
    }

    /** Whatever can be started from afar can be ended from as far: a stop that is refused is a trap. */
    @Test
    void stoppingAndWaitingReachAsFarAsFollowing() {
        assertEquals(SkillReach.LONGEST, SkillReach.of(SkillId.STOP));
        assertEquals(SkillReach.LONGEST, SkillReach.of(SkillId.WAIT));
    }
}
