package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.network.MealFact;
import dev.lohrel.plasticmemories.network.SkillResultCode;
import dev.lohrel.plasticmemories.skill.ItemOrder;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Optional;

/**
 * Lunch and dinner (ADR 033 §2): the game clock, where 0 ticks is 06:00. At a meal, a food request is
 * eaten together (§2.7); every other hour is snack time.
 */
final class MealTimes {
    private static final long TICKS_PER_DAY = 24_000;
    private static final long TICKS_PER_HOUR = 1_000;

    enum Meal {
        /** 10:00 to 15:00. */
        LUNCH(10, 15),
        /** 17:00 to 22:00. */
        DINNER(17, 22);

        final int fromHour;
        final int untilHour;

        Meal(int fromHour, int untilHour) {
            this.fromHour = fromHour;
            this.untilHour = untilHour;
        }
    }

    /** What a food request becomes (ADR 033 §2.7). */
    enum Plan {
        /** Not a meal, or not about food: as asked. */
        AS_ASKED,
        /** Nothing named, or "cook": she cooks two portions, and you eat together. */
        COOK_TOGETHER,
        /** Food named: she brings it for you and eats ready food of her own beside you. */
        BRING_AND_SHARE
    }

    private MealTimes() {
    }

    /** The next meal from a time that is not one: lunch from the evening through the morning, else dinner. */
    static Meal next(long dayTime) {
        long minuteOfDay = minuteOfDay(dayTime);
        return minuteOfDay >= Meal.LUNCH.untilHour * 60L && minuteOfDay < Meal.DINNER.untilHour * 60L
                ? Meal.DINNER : Meal.LUNCH;
    }

    private static long minuteOfDay(long dayTime) {
        long minutes = Math.floorMod(dayTime, TICKS_PER_DAY) * 60 / TICKS_PER_HOUR;
        return (minutes + 6 * 60) % (24 * 60);
    }

    /**
     * What the clock made of a request that started (ADR 033 §3), for her reply.
     *
     * @param cooking   whether a meal plan is cooking, not falling back on ready food
     * @param notCooked why she could not cook, when she fell back
     */
    static MealFact fact(Plan plan, SkillId skill, String detail, long dayTime, boolean cooking,
                         Optional<SkillResultCode> notCooked) {
        boolean lunch = at(dayTime).orElse(Meal.LUNCH) == Meal.LUNCH;
        return switch (plan) {
            case COOK_TOGETHER -> cooking
                    ? MealFact.of(lunch ? MealFact.Note.LUNCH_COOKED : MealFact.Note.DINNER_COOKED)
                    : new MealFact(lunch ? MealFact.Note.LUNCH_NOT_COOKED : MealFact.Note.DINNER_NOT_COOKED, notCooked);
            case BRING_AND_SHARE -> MealFact.of(lunch ? MealFact.Note.LUNCH_BROUGHT : MealFact.Note.DINNER_BROUGHT);
            case AS_ASKED -> switch (skill) {
                case COOK -> MealFact.of(MealFact.Note.COOKED_BETWEEN_MEALS);
                case GIVE_FOOD -> detail.isEmpty()
                        ? MealFact.of(next(dayTime) == Meal.LUNCH
                                ? MealFact.Note.SNACK_BEFORE_LUNCH : MealFact.Note.SNACK_BEFORE_DINNER)
                        : MealFact.NONE;
                default -> MealFact.NONE;
            };
        };
    }

    /** The meal at this day time, if it is one. */
    static Optional<Meal> at(long dayTime) {
        long minuteOfDay = minuteOfDay(dayTime);
        for (Meal meal : Meal.values()) {
            if (minuteOfDay >= meal.fromHour * 60L && minuteOfDay < meal.untilHour * 60L) {
                return Optional.of(meal);
            }
        }
        return Optional.empty();
    }

    /**
     * @param fetchedIsFood for FETCH_ITEM, whether the item named is food (kept in the kitchen)
     */
    static Plan plan(SkillId skill, String detail, Optional<Meal> meal, boolean fetchedIsFood) {
        if (meal.isEmpty()) {
            return Plan.AS_ASKED;
        }
        return switch (skill) {
            // "I'm hungry" may be read as her eating: at a meal it is the meal all the same (§2.7).
            case COOK, EAT, SHARE_MEAL -> Plan.COOK_TOGETHER;
            case GIVE_FOOD -> detail.isEmpty() || ItemOrder.parse(detail).map(ItemOrder::anyOfKind).orElse(false)
                    ? Plan.COOK_TOGETHER : Plan.BRING_AND_SHARE;
            case FETCH_ITEM -> fetchedIsFood ? Plan.BRING_AND_SHARE : Plan.AS_ASKED;
            default -> Plan.AS_ASKED;
        };
    }
}
