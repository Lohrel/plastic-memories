package dev.lohrel.plasticmemories.network;

import java.util.Optional;

/**
 * What the clock made of a food request (ADR 033 §3), for her reply to say in her own words: a meal
 * cooked or brought, a meal she could not cook for and why, a snack between meals, or cooking as asked
 * between meals.
 *
 * @param notCooked why she could not cook, for {@link Note#LUNCH_NOT_COOKED} and {@link Note#DINNER_NOT_COOKED}
 */
public record MealFact(Note note, Optional<SkillResultCode> notCooked) {
    public static final MealFact NONE = new MealFact(Note.NONE, Optional.empty());

    /** Sent by ordinal: only append. Unknown values read as NONE. */
    public enum Note {
        /** Not about food, or nothing to say. */
        NONE,
        /** Lunch: she cooks for the two of them and eats hers beside the player. */
        LUNCH_COOKED,
        DINNER_COOKED,
        /** Lunch: what the player named, brought, and she eats her own beside them. */
        LUNCH_BROUGHT,
        DINNER_BROUGHT,
        /** Lunch, but she cannot cook: ready food for both, eaten together. */
        LUNCH_NOT_COOKED,
        DINNER_NOT_COOKED,
        /** Not a meal time, and lunch is the next meal: a snack. */
        SNACK_BEFORE_LUNCH,
        SNACK_BEFORE_DINNER,
        /** Not a meal time, but the player asked her to cook: she does. */
        COOKED_BETWEEN_MEALS,
        /** Asked to eat with only raw food: she cooks it for herself first (ADR 036 §1.3). */
        HERSELF_COOKING,
        /** Asked to eat with nothing on her: she fetches something from the house, eaten beside the player. */
        HERSELF_FETCHING
    }

    public MealFact {
        note = note == null ? Note.NONE : note;
        notCooked = notCooked == null ? Optional.empty() : notCooked;
    }

    public static MealFact of(Note note) {
        return new MealFact(note, Optional.empty());
    }
}
