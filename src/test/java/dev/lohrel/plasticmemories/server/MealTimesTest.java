package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lohrel.plasticmemories.server.MealTimes.Meal;
import dev.lohrel.plasticmemories.server.MealTimes.Plan;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Optional;
import org.junit.jupiter.api.Test;

final class MealTimesTest {
    /** Day time at this clock hour and minute (0 ticks is 06:00). */
    private static long at(int hour, int minute) {
        return ((hour - 6 + 24) % 24) * 1000L + minute * 1000L / 60;
    }

    @Test
    void lunchIsTenToThreeAndDinnerFiveToTen() {
        assertEquals(Optional.empty(), MealTimes.at(at(9, 59)));
        assertEquals(Optional.of(Meal.LUNCH), MealTimes.at(at(10, 0)));
        assertEquals(Optional.of(Meal.LUNCH), MealTimes.at(at(12, 0)));
        assertEquals(Optional.of(Meal.LUNCH), MealTimes.at(at(14, 59)));
        assertEquals(Optional.empty(), MealTimes.at(at(15, 30)));
        assertEquals(Optional.of(Meal.DINNER), MealTimes.at(at(17, 0)));
        assertEquals(Optional.of(Meal.DINNER), MealTimes.at(at(21, 59)));
        assertEquals(Optional.empty(), MealTimes.at(at(22, 0)));
        assertEquals(Optional.empty(), MealTimes.at(at(7, 0)));
        assertEquals(Optional.empty(), MealTimes.at(at(2, 0)));
    }

    @Test
    void theDayCountsOn() {
        assertEquals(Optional.of(Meal.LUNCH), MealTimes.at(at(12, 0) + 24_000 * 5));
    }

    @Test
    void atAMealFoodIsEatenTogether() {
        Optional<Meal> lunch = Optional.of(Meal.LUNCH);
        assertEquals(Plan.COOK_TOGETHER, MealTimes.plan(SkillId.GIVE_FOOD, "", lunch, false));
        assertEquals(Plan.COOK_TOGETHER, MealTimes.plan(SkillId.GIVE_FOOD, "3", lunch, false));
        assertEquals(Plan.COOK_TOGETHER, MealTimes.plan(SkillId.COOK, "", lunch, false));
        assertEquals(Plan.BRING_AND_SHARE, MealTimes.plan(SkillId.GIVE_FOOD, "minecraft:apple 2", lunch, false));
        assertEquals(Plan.BRING_AND_SHARE, MealTimes.plan(SkillId.FETCH_ITEM, "minecraft:bread 1", lunch, true));
        assertEquals(Plan.AS_ASKED, MealTimes.plan(SkillId.FETCH_ITEM, "minecraft:oak_log 4", lunch, false));
        assertEquals(Plan.AS_ASKED, MealTimes.plan(SkillId.CHOP, "", lunch, false));
    }

    @Test
    void outsideAMealAsAsked() {
        assertEquals(Plan.AS_ASKED, MealTimes.plan(SkillId.GIVE_FOOD, "", Optional.empty(), false));
        assertEquals(Plan.AS_ASKED, MealTimes.plan(SkillId.COOK, "", Optional.empty(), false));
    }
}
