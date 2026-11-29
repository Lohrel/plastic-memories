package dev.lohrel.plasticmemories.skill;

/**
 * How far from an NPC a player may be when asking for a skill, in blocks. Chat reaches only as far as
 * {@code USUAL} (Earshot); the longer reach is left for typed commands such as {@code /plasticmemories stop}.
 */
public final class SkillReach {
    public static final double USUAL = 32.0;
    public static final double FOLLOW = 64.0;
    /** The farthest any request reaches: how far the NPC's state is told to a player talking to her. */
    public static final double LONGEST = FOLLOW;

    private SkillReach() {
    }

    public static double of(SkillId skill) {
        return switch (skill) {
            case FOLLOW, STOP, WAIT -> FOLLOW;
            default -> USUAL;
        };
    }
}
