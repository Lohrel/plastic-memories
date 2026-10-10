package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

/** Whether FallingTree, as it is set up, brings a whole tree down for her (ADR 027 §1). */
final class FallingTreeCompatTest {
    /** Her tree is oak, her axe an iron one. */
    private static final Predicate<String> OAK = entry -> entry.equals("minecraft:oak_log");
    private static final Predicate<String> IRON_AXE = entry -> entry.equals("minecraft:iron_axe");

    private static boolean fells(String json, int logs) {
        JsonObject settings = JsonParser.parseString(json).getAsJsonObject();
        return FallingTreeCompat.fells(settings, logs, OAK, IRON_AXE);
    }

    @Test
    void itsDefaultsFellTreesOfUpToAHundredLogs() {
        assertTrue(fells("{}", 100));
        assertFalse(fells("{}", 101));
    }

    @Test
    void aLargerLimitFellsLargerTrees() {
        assertTrue(fells("{\"trees\": {\"maxSize\": 1000, \"treeBreaking\": true}, \"sneakMode\": \"SNEAK_DISABLE\"}", 256));
    }

    /** Her hands never sneak, carry no player tags, and her axe has no chopper enchantment. */
    @Test
    void felledOnlyForSneakingTaggedOrEnchantedItFellsNothingForHer() {
        assertFalse(fells("{\"sneakMode\": \"SNEAK_ENABLE\"}", 5));
        assertFalse(fells("{\"player\": {\"allowedTags\": [\"lumberjack\"]}}", 5));
        assertTrue(fells("{\"player\": {\"allowedTags\": [\" \"]}, \"sneakMode\": \"IGNORE\"}", 5), "a blank tag requires nothing");
        assertFalse(fells("{\"enchantment\": {\"requireEnchantment\": true}}", 5));
        assertFalse(fells("{\"trees\": {\"treeBreaking\": false}}", 5));
    }

    /** Shifting down takes a log off the top for each cut at the bottom: the tree never comes down whole. */
    @Test
    void shiftingDownIsNotFelling() {
        assertFalse(fells("{\"trees\": {\"breakMode\": \"SHIFT_DOWN\"}}", 5));
        assertTrue(fells("{\"trees\": {\"breakMode\": \"FALL_ITEM\"}}", 5));
    }

    @Test
    void deniedWoodAndToolsAreNotFelledWith() {
        assertFalse(fells("{\"trees\": {\"deniedLogs\": [\"minecraft:oak_log\"]}}", 5));
        assertFalse(fells("{\"tools\": {\"denied\": [\"minecraft:iron_axe\"]}}", 5));
        assertFalse(fells("{\"tools\": {\"allowed\": [\"minecraft:diamond_axe\"]}}", 5));
        assertTrue(fells("{\"tools\": {\"allowed\": [\"minecraft:diamond_axe\"], \"ignoreTools\": true}}", 5));
    }

    /** Odd settings (a section that is not one) read as nothing set there. */
    @Test
    void anOddSectionReadsAsItsDefaults() {
        assertTrue(fells("{\"trees\": null, \"tools\": []}", 5));
    }
}
