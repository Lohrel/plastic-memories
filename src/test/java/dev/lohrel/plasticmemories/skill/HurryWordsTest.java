package dev.lohrel.plasticmemories.skill;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

final class HurryWordsTest {
    @Test
    void hurryWordsHurryHer() {
        for (String line : List.of("Hurry up and bring me some bread", "quick, get me an apple",
                "Bring me wood quickly", "go fast", "cook something ASAP", "bring me coal right now",
                "run and get the fish", "rush to the kitchen", "Come here now!", "HURRY!")) {
            assertTrue(HurryWords.in(line), line);
        }
    }

    @Test
    void everythingElseIsWalked() {
        for (String line : List.of("bring me some bread", "can you cook breakfast?", "the river runs east",
                "go now", "I'm hungry", "fetch me a quill")) {
            assertFalse(HurryWords.in(line), line);
        }
    }

    @Test
    void noRushIsNotAHurry() {
        for (String line : List.of("no rush, bring me some bread", "don't run, just get the fish",
                "Don’t hurry", "not so fast", "no need to hurry", "take your time, never rush")) {
            assertFalse(HurryWords.in(line), line);
        }
    }

    @Test
    void aHurryAfterANegatedOneStillCounts() {
        assertTrue(HurryWords.in("don't walk, run!"));
    }
}
