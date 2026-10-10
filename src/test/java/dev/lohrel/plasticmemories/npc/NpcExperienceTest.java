package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Her experience on the game's own curve (ADR 027 §1). */
final class NpcExperienceTest {
    @Test
    void levelsFollowAPlayersCurve() {
        assertEquals(0, NpcExperience.levelOf(6));
        assertEquals(1, NpcExperience.levelOf(7));
        // The game's own totals: 315 points make level 15, 352 level 16, 1395 level 30.
        assertEquals(15, NpcExperience.levelOf(315));
        assertEquals(14, NpcExperience.levelOf(314));
        assertEquals(16, NpcExperience.levelOf(352));
        assertEquals(30, NpcExperience.levelOf(1395));
        assertEquals(29, NpcExperience.levelOf(1394));
    }

    @Test
    void atDeathSevenPointsALevelAtMostAHundred() {
        assertEquals(0, NpcExperience.droppedAtDeath(6));
        assertEquals(35, NpcExperience.droppedAtDeath(NpcExperienceTest.totalFor(5)));
        assertEquals(100, NpcExperience.droppedAtDeath(1395));
    }

    private static int totalFor(int level) {
        int total = 0;
        for (int below = 0; below < level; below++) {
            total += NpcExperience.neededForNext(below);
        }
        return total;
    }
}
