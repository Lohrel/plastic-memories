package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.skill.SkillId;

/** What the player is told about a skill request. Worded per skill, so "started" says what started. */
final class SkillResultMessages {
    private SkillResultMessages() {
    }

    static String message(SkillId skill, SkillResultCode result) {
        return "[Plastic Memories] " + switch (result) {
            case STARTED -> started(skill);
            case SUCCESS -> success(skill);
            case NO_FOOD -> "No food: neither the NPC nor any container nearby has any.";
            case NO_PATH -> "The NPC could not get there.";
            case NPC_BUSY -> "The NPC is busy.";
            case RATE_LIMITED -> "Wait before asking for another task.";
            case OUT_OF_RANGE -> "The NPC is too far away.";
            case INVALID_NPC -> "The NPC is unavailable.";
            case UNSUPPORTED_NPC -> "That entity is unsupported.";
            case UNSUPPORTED_SKILL -> "That is not something an NPC can do yet.";
            case INVALID_REQUEST -> "Malformed request rejected.";
            case REPLAYED -> "Duplicate request rejected.";
            case INVENTORY_FULL -> "Your inventory is full.";
            case PERMISSION_DENIED -> "Permission denied.";
            case INTERRUPTED -> interrupted(skill);
            case NO_CONTAINER -> "No reachable food container was found nearby.";
            case NO_FURNACE -> "No furnace the NPC could reach was found nearby.";
            case NO_FUEL -> "Nothing to burn: the furnace needs fuel.";
            case NOTHING_TO_COOK -> "Nothing raw to cook was found nearby.";
            case RELATIONSHIP_TOO_LOW -> "The NPC does not know you well enough for that.";
            case NO_TARGET -> "Nothing nearby to work on was found.";
            case NPC_INVENTORY_FULL -> "The NPC has no room to carry anything.";
        };
    }

    private static String started(SkillId skill) {
        return switch (skill) {
            case COOK -> "Cooking: the NPC is looking for something raw and a furnace.";
            case GIVE_FOOD -> "Fetching food: the NPC is looking for something to bring you.";
            case FOLLOW -> "The NPC is following you. Ask them to wait to stop.";
            case HUG, KISS, WAVE, PUNCH_PLAYER, DANCE, SIT, SHOW_MOOD -> "The NPC turns to you.";
            case CHOP -> "The NPC goes to cut wood.";
            case FISH -> "The NPC goes to fish.";
            default -> "The NPC has started.";
        };
    }

    private static String success(SkillId skill) {
        return switch (skill) {
            case COOK, GIVE_FOOD -> "Food delivered.";
            case CHOP -> "Wood delivered.";
            case FISH -> "The catch is yours.";
            case FOLLOW, WAIT -> "The NPC is staying here.";
            case FACE_PLAYER -> "The NPC is paying attention.";
            case WAVE -> "The NPC waves at you.";
            case HUG -> "The NPC hugs you.";
            case KISS -> "The NPC kisses you.";
            case PUNCH_PLAYER -> "The NPC shoves you, grinning.";
            case DANCE -> "The NPC dances.";
            case SIT -> "The NPC settles down beside you.";
            case SHOW_MOOD -> "The NPC tells you how they feel.";
            default -> "Done.";
        };
    }

    private static String interrupted(SkillId skill) {
        return skill == SkillId.FOLLOW ? "The NPC has lost you and stopped following." : "The task was interrupted.";
    }

}
