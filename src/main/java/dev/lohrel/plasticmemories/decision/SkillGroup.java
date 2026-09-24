package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.List;

/**
 * The middle stage of the decision cascade (ADR 014): a few skills that belong together, within a
 * category. The router model picks one (or two, when unsure); only their skills are offered next.
 *
 * <p>The descriptions are the models' input and must match what they were trained with, word for
 * word (CatalogueContractTest checks them against the training catalogue). No group holds more than
 * five skills, so with "nothing" beside them the skill model never chooses among more than six.
 */
public enum SkillGroup {
    FOOD(SkillCategory.WORK, "food: cooking, eating, handing over food, sharing a meal",
            List.of(SkillId.COOK, SkillId.GIVE_FOOD, SkillId.SHARE_MEAL, SkillId.EAT)),
    GATHERING(SkillCategory.WORK, "gathering: wood, fish, ore, crops, hunting",
            List.of(SkillId.CHOP, SkillId.FISH, SkillId.PROSPECT, SkillId.HARVEST, SkillId.HUNT)),
    ITEMS(SkillCategory.WORK, "items: fetching something from a chest, putting things away, giving, trading, "
            + "sorting",
            List.of(SkillId.FETCH_ITEM, SkillId.STORE_ITEM, SkillId.GIVE_ITEM, SkillId.TRADE, SkillId.SORT_CHEST)),
    CRAFTING(SkillCategory.WORK, "crafting: making, smelting or repairing an item",
            List.of(SkillId.CRAFT, SkillId.SMELT, SkillId.REPAIR)),
    FARM(SkillCategory.WORK, "farm and animals: planting, feeding, breeding, shearing or milking",
            List.of(SkillId.PLANT, SkillId.FEED_ANIMALS, SkillId.BREED_ANIMALS, SkillId.TEND_ANIMALS)),
    GOING(SkillCategory.COMPANY, "going places: follow, wait, stop, lead the way, go home",
            List.of(SkillId.FOLLOW, SkillId.WAIT, SkillId.STOP, SkillId.SHOW_ME, SkillId.GO_HOME)),
    ATTENTION(SkillCategory.COMPANY, "attention: look at the player, or at something they point out",
            List.of(SkillId.FACE_PLAYER, SkillId.LOOK_THERE)),
    RESTING(SkillCategory.COMPANY, "resting: sit, sleep, bathe, watch the sky",
            List.of(SkillId.SIT, SkillId.WATCH_SKY, SkillId.BATH, SkillId.SLEEP)),
    PROTECTION(SkillCategory.COMPANY, "protection: guard a place, defend the player, keep watch, take shelter",
            List.of(SkillId.GUARD, SkillId.DEFEND_ME, SkillId.KEEP_WATCH, SkillId.TAKE_SHELTER)),
    TOUCH(SkillCategory.AFFECTION, "touch: a hug, a kiss, holding hands, petting an animal",
            List.of(SkillId.HUG, SkillId.KISS, SkillId.HOLD_HANDS, SkillId.PET_ANIMAL)),
    PLAY(SkillCategory.AFFECTION, "play: dance, sing, wave, bow, a playful shove",
            List.of(SkillId.DANCE, SkillId.SING, SkillId.WAVE, SkillId.BOW, SkillId.PUNCH_PLAYER)),
    FEELINGS(SkillCategory.AFFECTION, "feelings: how she feels, a gift",
            List.of(SkillId.SHOW_MOOD, SkillId.GIVE_GIFT));

    private final SkillCategory category;
    private final String description;
    private final List<SkillId> skills;

    SkillGroup(SkillCategory category, String description, List<SkillId> skills) {
        this.category = category;
        this.description = description;
        this.skills = skills;
    }

    public SkillCategory category() {
        return category;
    }

    public String description() {
        return description;
    }

    /** Its skills, built or not, in the order the models were trained to see them. */
    public List<SkillId> skills() {
        return skills;
    }

    /** The group a skill belongs to; null for NONE, which belongs to none. */
    public static SkillGroup of(SkillId skill) {
        for (SkillGroup group : values()) {
            if (group.skills.contains(skill)) {
                return group;
            }
        }
        return null;
    }
}
