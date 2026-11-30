package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.decision.ServerAnswer;
import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.npc.HomeContents;
import dev.lohrel.plasticmemories.skill.Fetching;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Locale;
import java.util.Optional;

/**
 * The server's first answer to a skill request, as the NPC's reply needs it (ADR 014). Failures are
 * worded as she would explain them to the player; the dialogue model puts them in her own words.
 */
public final class SkillOutcomes {
    /** Where she looks for things (ADR 027 §2): her home's areas, or the containers around her. */
    public enum Where {
        HOME,
        AROUND_HER,
        UNKNOWN;

        public static Where of(HomeContents.Access access) {
            return switch (access) {
                case NO_HOME, AWAY -> AROUND_HER;
                case UNKNOWN -> UNKNOWN;
                case STRANGER, MEMBER -> HOME;
            };
        }
    }

    private SkillOutcomes() {
    }

    /** Nothing named that she could look for (ADR 026): she asks which, rather than claim there is none. */
    public static ServerAnswer notSureWhichItem() {
        return ServerAnswer.failed("you are not sure which item the player means: ask them to name it");
    }

    public static ServerAnswer answer(SkillId skill, SkillResultCode result) {
        return answer(skill, result, 0, Optional.empty(), Where.HOME);
    }

    public static ServerAnswer answer(SkillId skill, SkillResultCode result, int amount, Optional<Fetching> fetching) {
        return answer(skill, result, amount, fetching, Where.HOME);
    }

    /**
     * For a fetch (ADR 025), what she went for, where, and how many: told when there are fewer than
     * asked as she sets off, how many she brought when she is done, and what was not there and where.
     *
     * @param amount how many she is bringing (STARTED) or brought (SUCCESS), from the server; 0 if unknown
     * @param where  where she looked, so a failure names the kitchen or the chests near her
     */
    public static ServerAnswer answer(SkillId skill, SkillResultCode result, int amount, Optional<Fetching> fetching,
                                      Where where) {
        return answer(skill, result, amount, fetching, where, Shortfall.NONE);
    }

    /**
     * @param shortfall why she brings fewer than asked, when the server said: she says it, not seem to hold back
     * @param meal      what the clock made of a food request (ADR 033 §3), told as she sets off
     */
    public static ServerAnswer answer(SkillId skill, SkillResultCode result, int amount, Optional<Fetching> fetching,
                                      Where where, Shortfall shortfall, MealFact meal) {
        ServerAnswer answer = answer(skill, result, amount, fetching, where, shortfall);
        if (result != SkillResultCode.STARTED || meal.note() == MealFact.Note.NONE) {
            return answer;
        }
        String said = mealFact(meal, where);
        return ServerAnswer.started(answer.reason().isEmpty() ? said : answer.reason() + "; " + said);
    }

    /** The clock's part, in the words the reply is told; she says it in her own (ADR 031). */
    static String mealFact(MealFact meal, Where where) {
        String why = meal.notCooked().map(code -> " (" + reason(SkillId.COOK, code, where) + ")").orElse("");
        return switch (meal.note()) {
            case LUNCH_COOKED -> "it is lunch time, so you cook a proper meal for the two of you: the player gets"
                    + " theirs and you eat yours beside them";
            case DINNER_COOKED -> "it is dinner time, so you cook a proper meal for the two of you: the player gets"
                    + " theirs and you eat yours beside them";
            case LUNCH_BROUGHT -> "it is lunch time: you bring the player what they asked for and eat something of"
                    + " your own beside them";
            case DINNER_BROUGHT -> "it is dinner time: you bring the player what they asked for and eat something of"
                    + " your own beside them";
            case LUNCH_NOT_COOKED -> "it is lunch time, but you cannot cook" + why + ", so you bring ready food"
                    + " instead and eat beside the player";
            case DINNER_NOT_COOKED -> "it is dinner time, but you cannot cook" + why + ", so you bring ready food"
                    + " instead and eat beside the player";
            case SNACK_BEFORE_LUNCH -> "it is not a meal time (lunch is from 10:00), so you bring a light snack,"
                    + " not a meal";
            case SNACK_BEFORE_DINNER -> "it is not a meal time (dinner is from 17:00), so you bring a light snack,"
                    + " not a meal";
            case COOKED_BETWEEN_MEALS -> "it is not a meal time, but the player asked you to cook, so you do";
            case HERSELF_COOKING -> "all the food you have is raw, so you go and cook it for yourself before you eat";
            case HERSELF_FETCHING -> "you have nothing to eat on you, so you fetch something from the house and eat it"
                    + " beside the player";
            case NONE -> "";
        };
    }

    /** @param shortfall why she brings fewer than asked, when the server said: she says it, not seem to hold back */
    public static ServerAnswer answer(SkillId skill, SkillResultCode result, int amount, Optional<Fetching> fetching,
                                      Where where, Shortfall shortfall) {
        if (fetching.isPresent()) {
            Fetching fetch = fetching.get();
            String things = fetch.itemName().isEmpty() ? "things to eat" : fetch.itemName();
            switch (result) {
                case STARTED -> {
                    // Fewer: why, when the server knows it (all there is, all she can carry), else only what
                    // she brings; the player's number only if they said one.
                    // Food with nothing named or counted is a snack of one or two (ADR 033 §2.4): no shortfall.
                    boolean snack = fetch.itemName().isEmpty() && !fetch.countSaid();
                    if (amount <= 0 || amount >= fetch.asked() || snack) {
                        return ServerAnswer.started();
                    }
                    String notAsked = fetch.countSaid() ? ", not the " + fetch.asked() + " the player asked for" : "";
                    return ServerAnswer.started(switch (shortfall) {
                        case ONLY_THERE -> (amount == 1 ? "there is only 1 " : "there are only " + amount + " ") + things
                                + fetch.area().map(area -> " " + looked(where, area)).orElse("") + notAsked
                                + ", and you bring " + (amount == 1 ? "it" : "them all");
                        case ALL_THERE_IS -> amount + " " + things + " is all there is, counting what you carry"
                                + notAsked + ", and you bring " + (amount == 1 ? "it" : "them all");
                        case CAN_CARRY -> "you can carry only " + amount + " " + things + notAsked
                                + "; there are more";
                        case NONE -> "you can bring only " + amount + " " + things + notAsked;
                    });
                }
                case SUCCESS -> {
                    return ServerAnswer.done(amount > 0 ? "you brought the player " + amount + " " + things : "");
                }
                case NO_ITEM -> {
                    return ServerAnswer.failed(fetch.itemName().isEmpty() || fetch.area().isEmpty()
                            ? "there is none of what the player asked for " + (where == Where.AROUND_HER
                                    ? "in the chests near you" : "in your home") + ", and you carry none"
                            : "you looked " + looked(where, fetch.area().get()) + " and found no " + fetch.itemName()
                                    + " there");
                }
                case NO_CONTAINER -> {
                    if (fetch.area().isPresent()) {
                        return ServerAnswer.failed("there is no chest " + place(where, fetch.area().get()));
                    }
                }
                default -> {
                }
            }
        }
        return switch (result) {
            case STARTED -> ServerAnswer.started();
            case SUCCESS -> ServerAnswer.done();
            default -> ServerAnswer.failed(reason(skill, result, where));
        };
    }

    /** Where a container is or is not: "in your kitchen", "near you". */
    private static String place(Where where, HomeArea area) {
        return switch (where) {
            case HOME -> "in your " + area.name().toLowerCase(Locale.ROOT);
            case AROUND_HER -> "near you";
            case UNKNOWN -> "where you looked";
        };
    }

    /** Where she looked inside containers: "in the kitchen", "in the chests near you". */
    private static String looked(Where where, HomeArea area) {
        return switch (where) {
            case HOME -> "in the " + area.name().toLowerCase(Locale.ROOT);
            case AROUND_HER -> "in the chests near you";
            case UNKNOWN -> "where you could";
        };
    }

    private static String reason(SkillId skill, SkillResultCode result, Where where) {
        return switch (result) {
            case NO_FOOD -> skill == SkillId.EAT
                    ? "you have nothing to eat, on you or in the chests you could look in, and the player is not"
                    + " holding out any food"
                    : where == Where.HOME
                    // The kitchen first, then the rest of the house (ADR 025, amended 2026-11-30).
                    ? "you looked in the kitchen and through the rest of the house and found no food, and you carry none"
                    : "you looked " + looked(where, HomeArea.KITCHEN) + " and found no food there, and you carry none";
            case NO_PATH -> "you cannot find a way to get there";
            case ASKER_OUT_OF_REACH -> "you could not get close enough to the player to hand it over, and you still "
                    + "have it";
            case HOME_TOO_FAR -> "your home is more than 60 blocks away, too far to go back for it, and there is"
                    + " none in the chests near you";
            case RAW_REFUSED -> "you would rather not eat what the player holds out to you: it is raw or spoiled"
                    + " (you are not hungry enough to eat it like that, and would rather it were cooked) or it would"
                    + " make you ill";
            case NO_BATH -> "your bathroom has no bath (no shallow water to sit in) and no shower, so you cannot wash at"
                    + " home";
            case BATHROOM_NOT_MARKED -> "you have not been shown which room of the house is the bathroom, so you do"
                    + " not know where to bathe at home";
            case NPC_BUSY -> "you are already in the middle of something";
            case RATE_LIMITED -> "you are being asked for too much at once";
            case OUT_OF_RANGE -> "the player is too far away from you";
            case INVENTORY_FULL -> "the player has no room left to carry anything";
            case INTERRUPTED -> "something interrupted you";
            case NO_CONTAINER -> "there is no chest " + place(where, HomeArea.KITCHEN);
            case NPC_INVENTORY_FULL -> "your hands are too full to carry anything more";
            case NO_FURNACE -> "there is no furnace " + place(where, HomeArea.KITCHEN);
            case NO_FUEL -> "there is nothing to burn, on you or " + looked(where, HomeArea.KITCHEN);
            case NOTHING_TO_COOK -> "there is nothing raw to cook, on you or " + looked(where, HomeArea.KITCHEN);
            case NO_HOME -> "you have no home of your own";
            case NOT_A_MEMBER -> "the player does not live in your home, and its things are not yours to give away";
            case RELATIONSHIP_TOO_LOW -> "you do not know the player well enough for that";
            case NO_ITEM -> "there is none of what the player asked for " + (where == Where.AROUND_HER
                    ? "in the chests near you" : "in your home") + ", and you carry none";
            case CONTAINERS_PROTECTED -> "the player is not allowed to open the chests or furnaces where it is kept, "
                    + "so you may not either";
            case CONTAINERS_BLOCKED -> "something is in the way of the chests or furnaces where it is kept: a block or "
                    + "an animal on the lid";
            case KITCHEN_NOT_MARKED -> "there is no kitchen in your home yet, so you know of no place where food is kept";
            case STORAGE_NOT_MARKED -> "there is no storage in your home yet, so you know of no place where things are kept";
            case BEDROOM_NOT_MARKED -> "there is no bedroom in your home yet, so you know of no place where clothes are kept";
            case NO_TOOL -> switch (skill) {
                case CHOP -> "you have no axe of your own to chop with";
                case FISH -> "you have no fishing rod of your own";
                default -> "you do not have the tool it takes";
            };
            case NO_TARGET -> switch (skill) {
                case BATH -> "there is no shallow water nearby to bathe in";
                case PET_ANIMAL -> "there is no animal nearby to pet";
                case SHOW_ME -> "you do not know of such a place nearby";
                case LOOK_THERE -> "you cannot see what the player means";
                case CHOP -> "there are no trees nearby";
                case FISH -> "there is no water nearby to fish in";
                default -> "there is nothing nearby to do it with";
            };
            // Refused for reasons of the game itself (permissions, a stale or malformed request):
            // nothing she could explain, only that it did not happen.
            default -> "you cannot do that right now";
        };
    }
}
