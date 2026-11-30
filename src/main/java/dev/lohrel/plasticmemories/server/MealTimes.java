package dev.lohrel.plasticmemories.server;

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

    /** The meal at this day time, if it is one. */
    static Optional<Meal> at(long dayTime) {
        long minutes = Math.floorMod(dayTime, TICKS_PER_DAY) * 60 / TICKS_PER_HOUR;
        long minuteOfDay = (minutes + 6 * 60) % (24 * 60);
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
            case COOK -> Plan.COOK_TOGETHER;
            case GIVE_FOOD -> detail.isEmpty() || ItemOrder.parse(detail).map(ItemOrder::anyOfKind).orElse(false)
                    ? Plan.COOK_TOGETHER : Plan.BRING_AND_SHARE;
            case FETCH_ITEM -> fetchedIsFood ? Plan.BRING_AND_SHARE : Plan.AS_ASKED;
            default -> Plan.AS_ASKED;
        };
    }
}
