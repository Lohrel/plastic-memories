package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The kind of thing a player is asking for, decided before which skill it is.
 *
 * <p>Choosing among fifteen skills at once is what made the NPC walk off to fetch food when asked
 * to wait: the skill that steals the answer is usually from a different part of life altogether.
 * Deciding the kind first, then the skill within it, measured eight points better on real chat
 * lines, mostly by never offering the thief in the first place.
 *
 * <p>The wording is the model's input and must match what it was trained with, exactly as the
 * skill descriptions must.
 */
public enum SkillCategory {
    LABOUR("the player wants work done: food, cooking, eating together, wood, fishing, fetching things"),
    PRESENCE("the player wants the villager to come, go somewhere, stay, stop, sit, bathe, "
            + "or look at something or at them"),
    SOCIAL("the player wants affection or play: a hug, a kiss, a dance, a greeting, a shove, petting an animal"),
    /** Conversation, questions, and everything that is not asking for anything. */
    TALKING("the player is talking, asking about the world, or saying nothing in particular");

    private final String description;

    SkillCategory(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }

    /** The options as the model reads them, in the order it was trained to expect. */
    public static Map<String, String> criteria() {
        Map<String, String> criteria = new LinkedHashMap<>();
        for (SkillCategory category : values()) {
            criteria.put(category.name(), category.description());
        }
        return criteria;
    }

    public static SkillCategory of(SkillId skill) {
        return switch (skill) {
            // A shared meal is company, but it is asked for in the words of food, and that is what the
            // first stage reads.
            case COOK, GIVE_FOOD, CHOP, FISH, HARVEST, HUNT, PROSPECT, GIVE_ITEM, TRADE, GUARD, SHARE_MEAL -> LABOUR;
            case FOLLOW, WAIT, STOP, FACE_PLAYER, SIT, GO_HOME, BATH, LOOK_THERE, WATCH_SKY, SHOW_ME -> PRESENCE;
            case WAVE, HUG, KISS, DANCE, PUNCH_PLAYER, SHOW_MOOD, PET_ANIMAL -> SOCIAL;
            case NONE -> TALKING;
        };
    }

    /** The skills of this kind, out of the ones the NPC could actually be asked for. */
    public List<SkillId> narrow(List<SkillId> available) {
        return available.stream().filter(skill -> of(skill) == this).toList();
    }
}
