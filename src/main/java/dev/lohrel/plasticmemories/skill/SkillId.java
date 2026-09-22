package dev.lohrel.plasticmemories.skill;

import java.util.List;
import java.util.Set;

/**
 * Every skill an NPC can be asked for, as listed in docs/SKILLS.md. Only the ones in
 * {@link #implemented()} can actually run; the rest exist so a request for them is recognised and
 * answered with "not yet" instead of being mistaken for something else.
 *
 * <p>Triggers are for the built-in rules engine and may be phrases, which are matched as whole
 * phrases. They are deliberately narrow: a word like "hit" or "mine" appears constantly in ordinary
 * talk, and a false match here makes an NPC act unasked. The model backend reads {@link
 * #description()} instead and needs no triggers at all.
 */
public enum SkillId {
    NONE(Set.of(), 0.0, -100, "no work is being asked for: greetings, small talk, questions"),

    // Work: multi-stage tasks with pathing, tools and inventory.
    COOK(Set.of("cook", "make food", "bring food", "make me a meal", "prepare food", "make dinner",
            "make supper", "bake bread"), 0.5, -100, "cook a meal or bring food to the player"),
    CHOP(Set.of("chop wood", "chop some wood", "cut wood", "cut down trees", "gather wood",
            "get wood", "get firewood", "fetch wood", "gather logs", "cut timber", "chop logs",
            "need wood", "need logs", "need firewood"),
            0.6, -100, "cut down trees, gather wood or logs"),
    HARVEST(Set.of("harvest", "harvest the wheat", "work the field", "work the fields", "farm",
            "tend the farm", "gather the crops", "collect the crops", "plant seeds"),
            0.6, -100, "farm: harvest crops, wheat, or replant a field"),
    FISH(Set.of("go fishing", "catch fish", "catch some fish", "fish for", "take the rod"),
            0.5, -100, "catch fish at a river or lake"),
    HUNT(Set.of("go hunt", "go hunting", "hunt a", "hunt some", "bring back game", "get meat"),
            0.8, -100, "hunt animals for meat"),
    PROSPECT(Set.of("go mine", "go mining", "mine some", "dig for ore", "mine ore", "mine coal",
            "bring me ore"), 0.9, -100, "mine for ore, stone or coal"),

    // Presence: cheap and used constantly.
    FOLLOW(Set.of("follow me", "come with me", "come along", "walk with me", "stay close"),
            0.2, -100, "come along with the player, follow them"),
    WAIT(Set.of("wait here", "stay here", "stay put", "stop following", "hold position", "wait for me"),
            0.1, -100, "stay here, stop following, wait in this spot"),
    FACE_PLAYER(Set.of("look at me", "face me", "pay attention", "listen to me"), 0.0, -80,
            "turn to face the player, pay attention"),
    GUARD(Set.of("keep watch", "stand guard", "guard the", "defend the", "watch over", "protect the"),
            0.7, -100, "stand watch, defend the village, keep lookout"),
    GO_HOME(Set.of("go home", "go to bed", "head home", "get some sleep", "you should rest"),
            0.2, -100, "go back home, go to bed, rest"),

    // Social: an animation, a sound and a line. The relationship gates are enforced, not implied.
    WAVE(Set.of("wave at me", "say hello", "greet me"), 0.0, -80, "wave or greet the player"),
    HUG(Set.of("hug me", "give me a hug", "hold me"), 0.1, 20, "hug the player"),
    KISS(Set.of("kiss me", "give me a kiss"), 0.2, 70, "kiss the player"),
    DANCE(Set.of("dance for me", "do a dance", "let's celebrate"), 0.2, 0, "dance, celebrate"),
    PUNCH_PLAYER(Set.of("punch me", "hit me", "fight me", "spar with me"), 0.3, -20,
            "hit or punch the player who asked"),
    SIT(Set.of("sit down", "take a seat", "have a seat"), 0.1, -100, "sit down, take a seat"),
    SHOW_MOOD(Set.of("how are you", "how do you feel", "what's your mood", "are you alright"),
            0.0, -80, "say plainly how they feel right now"),

    // Items.
    GIVE_ITEM(Set.of("give me that", "hand it over", "pass me", "share some"), 0.3, 0,
            "give the player something they are carrying"),
    TRADE(Set.of("want to trade", "let's trade", "do business", "can i buy", "sell me", "buy from you"),
            0.3, -20, "buy or sell goods, barter, do business");

    private final Set<String> triggers;
    private final double effort;
    private final int minimumRelationship;
    private final String description;

    SkillId(Set<String> triggers, double effort, int minimumRelationship, String description) {
        this.triggers = triggers;
        this.effort = effort;
        this.minimumRelationship = minimumRelationship;
        this.description = description;
    }

    /** Words or phrases that suggest this skill, for the built-in rules engine. */
    public Set<String> triggers() {
        return triggers;
    }

    /** How much work it is, 0 to 1. Bigger asks are easier for a tired or unfriendly NPC to refuse. */
    public double effort() {
        return effort;
    }

    /**
     * How much the NPC must like the player (-100 to 100) before this is even on the table. A
     * stranger is not asked whether they feel like kissing you; the request simply isn't one they
     * would entertain, so it never becomes an intent.
     *
     * <p>Only affection and favours are gated this way. Work is always understood, however much the
     * NPC dislikes the player: refusing it is the compliance decision's job, and an NPC who ignores
     * the words entirely would look broken rather than unwilling.
     */
    public int minimumRelationship() {
        return minimumRelationship;
    }

    public boolean allowedAt(int relationship) {
        return relationship >= minimumRelationship;
    }

    /**
     * What this skill means, in the words the decision model was trained on. Must match the
     * criteria column in docs/SKILLS.md: the model reads this text as its option.
     */
    public String description() {
        return description;
    }

    /** The skills the server can actually run today. */
    public static List<SkillId> implemented() {
        return List.of(COOK);
    }
}
