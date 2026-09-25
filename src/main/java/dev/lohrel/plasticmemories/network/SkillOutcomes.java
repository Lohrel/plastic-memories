package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.decision.ServerAnswer;
import dev.lohrel.plasticmemories.skill.SkillId;

/**
 * The server's first answer to a skill request, as the NPC's reply needs it (ADR 014). Failures are
 * worded as she would explain them to the player; the dialogue model puts them in her own words.
 */
public final class SkillOutcomes {
    private SkillOutcomes() {
    }

    public static ServerAnswer answer(SkillId skill, SkillResultCode result) {
        return switch (result) {
            case STARTED -> ServerAnswer.started();
            case SUCCESS -> ServerAnswer.done();
            default -> ServerAnswer.failed(reason(skill, result));
        };
    }

    private static String reason(SkillId skill, SkillResultCode result) {
        return switch (result) {
            case NO_FOOD -> skill == SkillId.EAT
                    ? "there is nothing to eat: the player is not holding any out, you have none, and no chest nearby has any"
                    : "there is no food, neither on you nor in any chest nearby";
            case NO_PATH -> "you cannot find a way to get there";
            case NPC_BUSY -> "you are already in the middle of something";
            case RATE_LIMITED -> "you are being asked for too much at once";
            case OUT_OF_RANGE -> "the player is too far away from you";
            case INVENTORY_FULL -> "the player has no room left to carry anything";
            case INTERRUPTED -> "something interrupted you";
            case NO_CONTAINER -> skill == SkillId.EAT
                    ? "there is nothing to eat: the player is not holding any out, you have none, and there is no chest nearby"
                    : "there is no chest with food anywhere nearby";
            case NPC_INVENTORY_FULL -> "your hands are too full to carry anything more";
            case NO_FURNACE -> "there is no furnace you can reach nearby";
            case NO_FUEL -> "there is nothing to burn, on you or in any chest nearby";
            case NOTHING_TO_COOK -> "there is nothing raw to cook anywhere nearby";
            case RELATIONSHIP_TOO_LOW -> "you do not know the player well enough for that";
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
