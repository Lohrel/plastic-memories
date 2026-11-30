package dev.lohrel.plasticmemories.skill;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

final class HurryWordsTest {
    @Test
    void hurryWordsHurryHer() {
        for (String line : List.of("Hurry up and bring me some bread", "quick, get me an apple",
                "Bring me wood quickly", "cook something ASAP", "run and get the fish", "rush to the kitchen",
                "HURRY!", "be quick about it", "make it quick")) {
            assertTrue(HurryWords.in(line), line);
        }
    }

    @Test
    void everythingElseIsWalked() {
        for (String line : List.of("bring me some bread", "can you cook breakfast?", "the river runs east",
                "go now", "I'm hungry", "fetch me a quill",
                // Play, 2026-11-30: the player's own bath, not a hurry.
                "Nope, I'm going to take a bath right now", "come here now!", "go fast",
                "take a quick bath", "have a quick shower", "I need a quick snack")) {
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
