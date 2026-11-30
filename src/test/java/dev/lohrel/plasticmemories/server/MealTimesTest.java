package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lohrel.plasticmemories.server.MealTimes.Meal;
import dev.lohrel.plasticmemories.server.MealTimes.Plan;
import dev.lohrel.plasticmemories.network.MealFact;
import dev.lohrel.plasticmemories.network.SkillResultCode;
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
        // "I'm hungry" read as her eating, or "eat together": at a meal, the meal.
        assertEquals(Plan.COOK_TOGETHER, MealTimes.plan(SkillId.EAT, "", lunch, false));
        assertEquals(Plan.COOK_TOGETHER, MealTimes.plan(SkillId.SHARE_MEAL, "", lunch, false));
        assertEquals(Plan.BRING_AND_SHARE, MealTimes.plan(SkillId.GIVE_FOOD, "minecraft:apple 2", lunch, false));
        assertEquals(Plan.BRING_AND_SHARE, MealTimes.plan(SkillId.FETCH_ITEM, "minecraft:bread 1", lunch, true));
        assertEquals(Plan.AS_ASKED, MealTimes.plan(SkillId.FETCH_ITEM, "minecraft:oak_log 4", lunch, false));
        assertEquals(Plan.AS_ASKED, MealTimes.plan(SkillId.CHOP, "", lunch, false));
    }

    @Test
    void outsideAMealAsAsked() {
        assertEquals(Plan.AS_ASKED, MealTimes.plan(SkillId.GIVE_FOOD, "", Optional.empty(), false));
        assertEquals(Plan.AS_ASKED, MealTimes.plan(SkillId.COOK, "", Optional.empty(), false));
        assertEquals(Plan.AS_ASKED, MealTimes.plan(SkillId.EAT, "", Optional.empty(), false));
    }

    @Test
    void theNextMealIsLunchFromTheEveningThroughTheMorning() {
        assertEquals(Meal.LUNCH, MealTimes.next(at(7, 0)));
        assertEquals(Meal.LUNCH, MealTimes.next(at(23, 0)));
        assertEquals(Meal.DINNER, MealTimes.next(at(15, 30)));
    }

    @Test
    void whatTheClockMadeOfItIsToldToHer() {
        assertEquals(MealFact.Note.LUNCH_COOKED, MealTimes.fact(Plan.COOK_TOGETHER, SkillId.GIVE_FOOD, "",
                at(12, 0), true, Optional.empty()).note());
        MealFact notCooked = MealTimes.fact(Plan.COOK_TOGETHER, SkillId.COOK, "", at(18, 0), false,
                Optional.of(SkillResultCode.NO_FURNACE));
        assertEquals(new MealFact(MealFact.Note.DINNER_NOT_COOKED, Optional.of(SkillResultCode.NO_FURNACE)), notCooked);
        assertEquals(MealFact.Note.DINNER_BROUGHT, MealTimes.fact(Plan.BRING_AND_SHARE, SkillId.GIVE_FOOD,
                "minecraft:apple 2", at(18, 0), false, Optional.empty()).note());
        assertEquals(MealFact.Note.SNACK_BEFORE_DINNER, MealTimes.fact(Plan.AS_ASKED, SkillId.GIVE_FOOD, "",
                at(15, 30), false, Optional.empty()).note());
        assertEquals(MealFact.Note.SNACK_BEFORE_LUNCH, MealTimes.fact(Plan.AS_ASKED, SkillId.GIVE_FOOD, "",
                at(8, 0), false, Optional.empty()).note());
        assertEquals(MealFact.Note.COOKED_BETWEEN_MEALS, MealTimes.fact(Plan.AS_ASKED, SkillId.COOK, "",
                at(16, 0), true, Optional.empty()).note());
        assertEquals(MealFact.NONE, MealTimes.fact(Plan.AS_ASKED, SkillId.GIVE_FOOD, "minecraft:apple 2",
                at(16, 0), false, Optional.empty()));
        assertEquals(MealFact.NONE, MealTimes.fact(Plan.AS_ASKED, SkillId.CHOP, "", at(16, 0), false, Optional.empty()));
    }
}
