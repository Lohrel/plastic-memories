package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.skill.SkillId;
import org.junit.jupiter.api.Test;

final class SkillRequestDetailTest {
    @Test
    void onlyShowMeTakesAnArgumentAndOnlyAKnownPlace() {
        assertTrue(SkillServerPayloadHandler.validDetail(SkillId.SHOW_ME, "LIBRARY"));
        assertTrue(SkillServerPayloadHandler.validDetail(SkillId.SHOW_ME, ""));
        assertTrue(SkillServerPayloadHandler.validDetail(SkillId.HUG, ""));
        assertFalse(SkillServerPayloadHandler.validDetail(SkillId.SHOW_ME, "library"));
        assertFalse(SkillServerPayloadHandler.validDetail(SkillId.WAIT, "LIBRARY"),
                "an argument on a skill that takes none is a request this build never made");
    }

    /** ADR 025: an item that exists and a count; for food, food. Anything else was never sent by this build. */
    @Test
    void fetchingTakesAnItemThatExistsAndACount() {
        assertTrue(SkillServerPayloadHandler.validDetail(SkillId.FETCH_ITEM, "minecraft:iron_ingot 8"));
        assertTrue(SkillServerPayloadHandler.validDetail(SkillId.FETCH_ITEM, ""), "none of what was asked is there");
        assertFalse(SkillServerPayloadHandler.validDetail(SkillId.FETCH_ITEM, "minecraft:no_such_thing 8"));
        assertFalse(SkillServerPayloadHandler.validDetail(SkillId.FETCH_ITEM, "minecraft:air 1"));
        assertFalse(SkillServerPayloadHandler.validDetail(SkillId.FETCH_ITEM, "8"), "fetching names its item");

        assertTrue(SkillServerPayloadHandler.validDetail(SkillId.GIVE_FOOD, "minecraft:apple 12"));
        assertTrue(SkillServerPayloadHandler.validDetail(SkillId.GIVE_FOOD, "12"));
        assertTrue(SkillServerPayloadHandler.validDetail(SkillId.GIVE_FOOD, ""));
        assertFalse(SkillServerPayloadHandler.validDetail(SkillId.GIVE_FOOD, "minecraft:iron_ingot 3"), "not food");
        assertFalse(SkillServerPayloadHandler.validDetail(SkillId.SHARE_MEAL, "minecraft:apple 2"));
        assertFalse(SkillServerPayloadHandler.validDetail(SkillId.SHOW_ME, "minecraft:apple 2"));
    }
}
