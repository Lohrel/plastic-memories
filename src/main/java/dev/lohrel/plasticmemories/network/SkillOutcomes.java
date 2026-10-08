package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.decision.ServerAnswer;
import dev.lohrel.plasticmemories.skill.Fetching;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Locale;
import java.util.Optional;

/**
 * The server's first answer to a skill request, as the NPC's reply needs it (ADR 014). Failures are
 * worded as she would explain them to the player; the dialogue model puts them in her own words.
 */
public final class SkillOutcomes {
    private SkillOutcomes() {
    }

    public static ServerAnswer answer(SkillId skill, SkillResultCode result) {
        return answer(skill, result, 0, Optional.empty());
    }

    /**
     * For a fetch (ADR 025), what she went for, where, and how many: told when there are fewer than
     * asked as she sets off, how many she brought when she is done, and what was not there and where.
     *
     * @param amount how many she is bringing (STARTED) or brought (SUCCESS), from the server; 0 if unknown
     */
    public static ServerAnswer answer(SkillId skill, SkillResultCode result, int amount, Optional<Fetching> fetching) {
        if (fetching.isPresent()) {
            Fetching fetch = fetching.get();
            String things = fetch.itemName().isEmpty() ? "things to eat" : fetch.itemName();
            switch (result) {
                case STARTED -> {
                    // Fewer may be all there is or all she can carry: she says what she brings, not
                    // why, and quotes the player's number only if they said one.
                    if (amount <= 0 || amount >= fetch.asked()) {
                        return ServerAnswer.started();
                    }
                    return ServerAnswer.started("you can bring only " + amount + " " + things
                            + (fetch.countSaid() ? ", not the " + fetch.asked() + " the player asked for" : ""));
                }
                case SUCCESS -> {
                    return ServerAnswer.done(amount > 0 ? "you brought the player " + amount + " " + things : "");
                }
                case NO_ITEM -> {
                    return ServerAnswer.failed(fetch.itemName().isEmpty() || fetch.area().isEmpty()
                            ? "there is none of what the player asked for in your home, and you carry none"
                            : "you looked in the " + where(fetch) + " and found no " + fetch.itemName()
                                    + ", and you carry none");
                }
                case NO_CONTAINER -> {
                    if (fetch.area().isPresent()) {
                        return ServerAnswer.failed("there is no chest in your " + where(fetch));
                    }
                }
                default -> {
                }
            }
        }
        return switch (result) {
            case STARTED -> ServerAnswer.started();
            case SUCCESS -> ServerAnswer.done();
            default -> ServerAnswer.failed(reason(skill, result));
        };
    }

    private static String where(Fetching fetch) {
        return fetch.area().orElseThrow().name().toLowerCase(Locale.ROOT);
    }

    private static String reason(SkillId skill, SkillResultCode result) {
        return switch (result) {
            case NO_FOOD -> skill == SkillId.EAT
                    ? "you have nothing to eat, and the player is not holding out any food"
                    : "you looked in the kitchen and found no food there, and you carry none";
            case NO_PATH -> "you cannot find a way to get there";
            case NPC_BUSY -> "you are already in the middle of something";
            case RATE_LIMITED -> "you are being asked for too much at once";
            case OUT_OF_RANGE -> "the player is too far away from you";
            case INVENTORY_FULL -> "the player has no room left to carry anything";
            case INTERRUPTED -> "something interrupted you";
            case NO_CONTAINER -> "there is no chest in your kitchen";
            case NPC_INVENTORY_FULL -> "your hands are too full to carry anything more";
            case NO_FURNACE -> "there is no furnace in your kitchen";
            case NO_FUEL -> "there is nothing to burn, on you or in the kitchen";
            case NOTHING_TO_COOK -> "there is nothing raw to cook, on you or in the kitchen";
            case NO_HOME -> "you have no home of your own, and you do not take things from chests that are not yours";
            case NOT_A_MEMBER -> "the player does not live in your home, and its things are not yours to give away";
            case RELATIONSHIP_TOO_LOW -> "you do not know the player well enough for that";
            case NO_ITEM -> "there is none of what the player asked for in your home, and you carry none";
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
