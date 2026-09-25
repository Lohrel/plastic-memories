package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The first stage of the decision cascade (ADR 014): what kind of thing a player is asking for.
 * TALKING means nothing is asked for; BEYOND, something no villager could do.
 *
 * <p>Choosing among every skill at once is what made the NPC walk off to fetch food when asked to
 * wait: the skill that steals the answer is usually from a different part of life altogether.
 *
 * <p>The wording is the model's input and must match what it was trained with, word for word
 * (CatalogueContractTest checks it against the training catalogue).
 */
public enum SkillCategory {
    // Each says who acts (ADR 023): a request is something asked of her; what the player tells of
    // their own doings asks nothing, and is TALKING.
    WORK("the player asks her to do work: food and eating, gathering, fetching or putting away "
            + "items, crafting, farming and animals"),
    COMPANY("the player asks her to come along, go somewhere, stay, stop, rest, look at "
            + "something, or keep them safe"),
    AFFECTION("the player asks her for affection or play, or gives it for her to return: a hug, a "
            + "kiss, a dance, a song, a greeting, a playful shove, petting an animal, a gift"),
    TALKING("nothing is asked of her: the player is talking, asking questions, or telling what they "
            + "themselves are doing or will do"),
    BEYOND("the player asks her for something no villager could do: attack or kill someone, build, "
            + "fly, travel to other worlds, or make things appear");

    private final String description;

    SkillCategory(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }

    /** The options as the model reads them. */
    public static Map<String, String> criteria() {
        Map<String, String> criteria = new LinkedHashMap<>();
        for (SkillCategory category : values()) {
            criteria.put(category.name(), category.description());
        }
        return criteria;
    }

    /** Whether a skill is of this kind; NONE is TALKING's, and nothing is BEYOND's. */
    public boolean holds(SkillId skill) {
        SkillGroup group = SkillGroup.of(skill);
        return group == null ? this == TALKING && skill == SkillId.NONE : group.category() == this;
    }

    /** The skills of this kind, out of the ones the NPC could actually be asked for. */
    public List<SkillId> narrow(List<SkillId> available) {
        return available.stream().filter(this::holds).toList();
    }
}
