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
            case NO_FOOD -> skill == SkillId.EAT
                    ? "No food: the NPC has none, and you are not holding any out."
                    : "No food: neither the NPC nor where she looked has any.";
            case NO_PATH -> "The NPC could not get there.";
            case ASKER_OUT_OF_REACH -> "The NPC could not reach you to hand it over and still has it. "
                    + "Stand where she can walk up to you.";
            case HOME_TOO_FAR -> "The NPC's home is more than 60 blocks away, and there was none near her. ";
            case RAW_REFUSED -> "The NPC won't eat that: raw or spoiled food only when starving, and nothing that makes her ill. ";
            case NO_BATH -> "The bathroom has no bath and no shower: put shallow water (one block deep) inside it, "
                    + "or mark a shower with the home deed. ";
            case BATHROOM_NOT_MARKED -> "No bathroom is marked: mark one with the home deed. ";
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
            case NO_CONTAINER -> "No chest where the NPC looked. In her home it must stand inside the area for that "
                    + "kind of thing (food: kitchen, armour: bedroom, the rest: storage), marked with the Home Deed "
                    + "from floor to ceiling. Without a home: near her.";
            case NO_FURNACE -> "No furnace where the NPC looked. In her home it must stand inside her kitchen, marked "
                    + "with the Home Deed from floor to ceiling. Without a home: near her.";
            case KITCHEN_NOT_MARKED -> notMarked("kitchen", "food is");
            case STORAGE_NOT_MARKED -> notMarked("storage", "everything but food and clothes is");
            case BEDROOM_NOT_MARKED -> notMarked("bedroom", "armour and clothes are");
            case NO_FUEL -> "Nothing to burn: the furnace needs fuel.";
            case NOTHING_TO_COOK -> "Nothing raw to cook, on the NPC or in her kitchen.";
            case RELATIONSHIP_TOO_LOW -> "The NPC does not know you well enough for that.";
            case NO_TARGET -> switch (skill) {
                case BATH -> "No shallow water nearby to bathe in.";
                case PET_ANIMAL -> "No animal nearby to pet.";
                case SHOW_ME -> "The NPC does not know of such a place nearby.";
                default -> "Nothing nearby to work on was found.";
            };
            case NPC_INVENTORY_FULL -> "The NPC has no room to carry anything.";
            case NO_HOME -> "The NPC has no home. Mark one with a Home Deed.";
            case NOT_A_MEMBER -> "You do not belong to the NPC's home: she takes nothing from it for you.";
            case NO_ITEM -> "None of that where the NPC looked: in her home, food is kept in the kitchen, armour in the bedroom, the rest in storage.";
            case CONTAINERS_PROTECTED -> "Protected: you may not open those containers, so the NPC may not either.";
            case CONTAINERS_BLOCKED -> "Something is in the way: a block or an animal on the container.";
            case NO_TOOL -> switch (skill) {
                case CHOP -> "The NPC has no axe of her own (one she holds for someone is theirs). Give her one.";
                case FISH -> "The NPC has no fishing rod of her own (one she holds for someone is theirs). Give her one.";
                default -> "The NPC does not have the tool for that.";
            };
        };
    }

    /** Only the home's owner can mark it; the home itself must reach from floor to ceiling for a room to fit. */
    private static String notMarked(String area, String kept) {
        return "Her home has no " + area + " marked, where " + kept + " kept. Its owner can mark it with the Home "
                + "Deed: sneak and right-click the air until it says \"Marking the " + area + "\", then click a floor "
                + "corner and the opposite ceiling corner around the chests.";
    }

    private static String started(SkillId skill) {
        return switch (skill) {
            case COOK -> "Cooking: the NPC is looking for something raw and a furnace.";
            case GIVE_FOOD -> "Fetching food: the NPC is looking for something to bring you.";
            case FETCH_ITEM -> "Fetching: the NPC goes to get what you asked for.";
            case FOLLOW -> "The NPC is following you. Ask them to stop, or to wait somewhere.";
            case WAIT -> "The NPC goes to wait there.";
            case BATH -> "The NPC goes to take a bath.";
            case LOOK_THERE -> "The NPC looks where you are pointing.";
            case WATCH_SKY -> "The NPC comes to sit with you.";
            case PET_ANIMAL -> "The NPC goes over to the animal.";
            case SHOW_ME -> "The NPC leads the way.";
            case SHARE_MEAL -> "The NPC goes to get something to eat.";
            case EAT -> "The NPC has a bite to eat.";
            case HUG, KISS, WAVE, PUNCH_PLAYER, DANCE, SIT, SHOW_MOOD, FACE_PLAYER -> "The NPC turns to you.";
            case CHOP -> "The NPC goes to cut wood.";
            case FISH -> "The NPC goes to fish.";
            default -> "The NPC has started.";
        };
    }

    private static String success(SkillId skill) {
        return switch (skill) {
            case COOK, GIVE_FOOD -> "Food delivered.";
            case CHOP -> "Wood delivered.";
            case FETCH_ITEM -> "Delivered.";
            case FISH -> "The catch is yours.";
            case FOLLOW -> "The NPC stops following you.";
            case WAIT -> "The NPC stops waiting.";
            case STOP -> "The NPC stops.";
            case BATH -> "The NPC finishes bathing.";
            case LOOK_THERE -> "The NPC has a good look.";
            case WATCH_SKY -> "The NPC gets up again.";
            case PET_ANIMAL -> "The NPC gives the animal a last pat.";
            case SHOW_ME -> "Here it is.";
            case SHARE_MEAL, EAT -> "The NPC finishes eating.";
            case FACE_PLAYER -> "The NPC is paying attention.";
            case WAVE -> "The NPC waves at you.";
            case HUG -> "The NPC hugs you.";
            case KISS -> "The NPC kisses you.";
            case PUNCH_PLAYER -> "The NPC gives you a playful shove.";
            case DANCE -> "The NPC dances.";
            case SIT -> "The NPC settles down beside you.";
            case SHOW_MOOD -> "The NPC tells you how they feel.";
            default -> "Done.";
        };
    }

    private static String interrupted(SkillId skill) {
        return switch (skill) {
            case FOLLOW -> "The NPC has lost you and stopped following.";
            case WAIT -> "The NPC stopped waiting.";
            default -> "The task was interrupted.";
        };
    }

}
