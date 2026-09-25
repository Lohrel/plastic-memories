package dev.lohrel.plasticmemories.skill;

import java.util.List;
import java.util.Set;

/**
 * Every skill an NPC can be asked for, as listed in docs/SKILLS.md. Only the ones in
 * {@link #implemented()} can actually run; the rest exist so a request for them is recognised and
 * answered with "not yet" instead of being mistaken for something else, except the {@link #retired()}
 * ones, which are never offered at all.
 *
 * <p>Skill results are sent by ordinal, so constants may be appended but never reordered or
 * removed without a protocol bump: an older client would read a different skill entirely.
 *
 * <p>Triggers are for the built-in rules engine and may be phrases, which are matched as whole
 * phrases. They are deliberately narrow: a word like "hit" or "mine" appears constantly in ordinary
 * talk, and a false match here makes an NPC act unasked. The model backend reads {@link
 * #description()} instead and needs no triggers at all.
 */
public enum SkillId {
    // The wording matters: it is what the model reads as the "nothing was asked for" option, and
    // narration is named because players write half their turns as narration.
    NONE(Set.of(), 0.0, -100, "nothing is asked of her: greetings, small talk, questions, or the player "
            + "telling what they themselves are doing or will do"),

    // Work: multi-stage tasks with pathing, tools and inventory.
    // Cooking and fetching are different jobs: one stands at a furnace, the other opens a chest.
    COOK(Set.of("cook", "cook me", "cook something", "cook dinner", "cook supper", "roast",
            "grill", "cook a meal", "prepare a meal"), 0.7, -100,
            "cook raw food at a furnace and bring the cooked meal to the player"),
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
    // Waiting is somewhere: the spot the player is looking at, or where the NPC stands.
    WAIT(Set.of("wait here", "stay here", "stay put", "wait there", "hold position", "wait for me"),
            0.1, -100, "go and wait in a spot, here or over there, and stay until told otherwise"),
    FACE_PLAYER(Set.of("look at me", "face me", "pay attention", "listen to me"), 0.0, -80,
            "turn to face the player, pay attention"),
    GUARD(Set.of("keep watch", "stand guard", "guard the", "defend the", "watch over", "protect the"),
            0.7, -100, "stand guard over a place: here, the house, the village"),
    GO_HOME(Set.of("go home", "go to bed", "head home", "get some sleep", "you should rest"),
            0.2, -100, "go back home"),

    // Social: an animation, a sound and a line. The relationship gates are enforced, not implied.
    WAVE(Set.of("wave at me", "say hello", "greet me"), 0.0, -80, "wave or greet the player"),
    HUG(Set.of("hug me", "give me a hug", "hold me"), 0.1, 20, "hug the player, or hug them back"),
    KISS(Set.of("kiss me", "give me a kiss"), 0.2, 70, "kiss the player, or kiss them back"),
    DANCE(Set.of("dance for me", "do a dance", "let's celebrate"), 0.2, 0, "dance, celebrate"),
    PUNCH_PLAYER(Set.of("punch me", "hit me", "fight me", "spar with me"), 0.3, -20,
            "hit or punch the player who asked"),
    SIT(Set.of("sit down", "take a seat", "have a seat"), 0.1, -100, "sit down, take a seat"),
    // Retired (ADR 023): "how are you?" is conversation, which the reply answers. Kept for its place:
    // results are sent by ordinal.
    SHOW_MOOD(Set.of(), 0.0, -80, "say plainly how they feel right now"),

    // Items.
    GIVE_ITEM(Set.of("give me that", "hand it over", "pass me", "share some"), 0.3, 0,
            "give the player something they are carrying"),
    TRADE(Set.of("want to trade", "let's trade", "do business", "can i buy", "sell me", "buy from you"),
            0.3, -20, "buy or sell goods, barter, do business"),
    // Appended rather than slotted in beside COOK: results travel by ordinal.
    GIVE_FOOD(Set.of("bring food", "bring me food", "give me food", "something to eat",
            "get me food", "i need food", "hand me food", "share your food", "fetch me food",
            "anything to eat"), 0.4, -100,
            "give the player food for the player to eat, fetching it from a nearby chest if they carry none"),
    // Stopping is not waiting somewhere: it ends whatever the NPC was doing, right where they are.
    STOP(Set.of("stop it", "stop that", "stop following", "cut it out", "never mind",
            "forget it", "that's enough"), 0.0, -100, "stop whatever you are doing right now"),
    BATH(Set.of("take a bath", "have a bath", "go bathe", "wash up", "get washed", "go wash"),
            0.3, -100, "take a bath in nearby water, bathe, wash"),
    // Moments shared with the player. Each one tells the dialogue what the NPC actually sees.
    LOOK_THERE(Set.of("look at that", "look over there", "look there", "check that out",
            "see that", "look at this"), 0.0, -100, "look at what the player is pointing at"),
    WATCH_SKY(Set.of("watch the sunset", "watch the sunrise", "watch the stars", "look at the stars",
            "watch the sky", "look at the sky", "stargaze"), 0.1, 0,
            "sit with the player and watch the sky, the sunset or the stars"),
    PET_ANIMAL(Set.of("pet the", "pet my", "stroke the", "pet him", "pet her", "pet it"), 0.1, -100,
            "pet or stroke an animal, a dog, a cat"),
    SHOW_ME(Set.of("show me the way", "take me to", "lead me to", "show me where", "show me around",
            "lead the way"), 0.3, -100, "show the player the way somewhere, lead them to a place"),
    // Retired (ADR 023): sharing a meal is her eating, with the player (EAT). Kept for its place.
    SHARE_MEAL(Set.of(), 0.2, -20, "sit down and eat a meal together with the player"),

    // Added with the catalogue (ADR 014), appended because results are sent by ordinal. Those not built
    // yet are offered to the model with their group, so a request for one is read for what it is and
    // answered in character as not yet possible, never mistaken for another skill. No triggers: only
    // the model picks them. EAT has been built since, and took SHARE_MEAL's triggers when that was
    // folded into it (ADR 023).
    EAT(Set.of("eat together", "eat with me", "share a meal", "have lunch with me", "have dinner with me",
            "join me for dinner"), 0.1, -100, "eat something herself, alone or together with the player"),
    FETCH_ITEM(Set.of(), 0.3, 0, "bring the player a particular item from a chest or storage"),
    STORE_ITEM(Set.of(), 0.3, 0, "put items away in a chest"),
    SORT_CHEST(Set.of(), 0.4, 0, "sort or tidy up a chest"),
    CRAFT(Set.of(), 0.4, 0, "craft or make an item"),
    SMELT(Set.of(), 0.4, 0, "smelt ore or other things in a furnace"),
    REPAIR(Set.of(), 0.4, 0, "repair a tool, weapon or armour"),
    PLANT(Set.of(), 0.5, 0, "plant seeds, saplings or crops"),
    FEED_ANIMALS(Set.of(), 0.3, 0, "feed the animals"),
    BREED_ANIMALS(Set.of(), 0.4, 0, "breed animals"),
    TEND_ANIMALS(Set.of(), 0.4, 0, "shear sheep or milk cows"),
    SLEEP(Set.of(), 0.1, -100, "go to sleep, go to bed"),
    DEFEND_ME(Set.of(), 0.6, 0, "fight off whatever attacks the player"),
    KEEP_WATCH(Set.of(), 0.5, 0, "keep watch while the player rests, and warn them of danger"),
    TAKE_SHELTER(Set.of(), 0.2, -100, "get indoors or somewhere safe"),
    HOLD_HANDS(Set.of(), 0.1, 40, "hold the player's hand"),
    SING(Set.of(), 0.2, 0, "sing a song"),
    BOW(Set.of(), 0.0, -80, "bow to the player, or curtsy"),
    GIVE_GIFT(Set.of(), 0.3, 30, "give the player a gift, such as a flower");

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

    /** How much work it is, 0 to 1. From 0.5 up it is heavy work, which a tired or foul-tempered NPC turns down. */
    public double effort() {
        return effort;
    }

    /**
     * How much the NPC must like the player (-100 to 100) to do this. Below it the request is still
     * read for what it is, and refused as that (Willingness, ADR 022); the server checks it again.
     * Only affection and favours are gated this way.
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

    /** Skills taken out of the catalogue (ADR 023): kept for their place in the order, never offered or run. */
    public static Set<SkillId> retired() {
        return Set.of(SHOW_MOOD, SHARE_MEAL);
    }

    /** The skills the server can actually run today. */
    public static List<SkillId> implemented() {
        return List.of(COOK, GIVE_FOOD, CHOP, FISH, FOLLOW, WAIT, STOP, FACE_PLAYER,
                WAVE, HUG, KISS, PUNCH_PLAYER, DANCE, SIT, BATH,
                LOOK_THERE, WATCH_SKY, PET_ANIMAL, SHOW_ME, EAT);
    }

    /**
     * Skills that are allowed while the NPC is busy, because they are how the player stops what is
     * going on. Refusing "stop" on the grounds of being busy would be a trap.
     */
    public boolean allowedWhileBusy() {
        return this == STOP || this == WAIT || this == FACE_PLAYER || this == LOOK_THERE;
    }

    /**
     * Skills that only turn the NPC's head when it is already doing something, rather than taking it
     * away from what it is doing.
     */
    public boolean glance() {
        return this == FACE_PLAYER || this == LOOK_THERE;
    }

    /** Skills that happen between two people rather than out in the world. */
    public boolean social() {
        return this == WAVE || this == HUG || this == KISS || this == PUNCH_PLAYER
                || this == DANCE || this == SIT;
    }
}
