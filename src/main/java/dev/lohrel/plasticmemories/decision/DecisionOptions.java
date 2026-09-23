package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.ArrayList;
import java.util.List;

/**
 * Which skills to put in front of the decision engine.
 *
 * <p>The model answers over every option at once, which costs a fixed number of slots: fifteen
 * skills and "nothing was asked for". Every skill the mod can run fits today, so this offers all of
 * them and lets the model read the message. An earlier version narrowed the list by matching
 * English trigger phrases, which quietly made the mod monolingual: a player asking for a hug in
 * Portuguese never had HUG on the list to be chosen.
 *
 * <p>The order below only decides who loses a slot once there are more skills than slots, so the
 * everyday ones come first.
 */
public final class DecisionOptions {
    /** One of the sixteen slots belongs to "nothing was asked for". */
    public static final int MAX_OPTIONS = 15;

    /** Everyday skills first: a player asks for food or company far more often than for a dance. */
    private static final List<SkillId> PRIORITY = List.of(
            SkillId.GIVE_FOOD,
            SkillId.COOK,
            SkillId.CHOP,
            SkillId.FISH,
            SkillId.FOLLOW,
            SkillId.WAIT,
            SkillId.FACE_PLAYER,
            SkillId.WAVE,
            SkillId.SHOW_MOOD,
            SkillId.HUG,
            SkillId.SIT,
            SkillId.DANCE,
            SkillId.KISS,
            SkillId.PUNCH_PLAYER);

    private DecisionOptions() {
    }

    /**
     * @param possible skills the server could actually run right now, so the engine is never
     *                 offered something that would fail the moment it was chosen
     */
    public static List<SkillId> offer(NpcState state, List<SkillId> possible) {
        List<SkillId> allowed = possible.stream()
                .filter(skill -> skill != SkillId.NONE)
                .filter(skill -> skill.allowedAt(state.relationship()))
                .toList();

        List<SkillId> offered = new ArrayList<>();
        for (SkillId skill : PRIORITY) {
            if (offered.size() < MAX_OPTIONS && allowed.contains(skill)) {
                offered.add(skill);
            }
        }
        // Anything new that nobody has placed in the order yet still gets a chance.
        for (SkillId skill : allowed) {
            if (offered.size() < MAX_OPTIONS && !offered.contains(skill)) {
                offered.add(skill);
            }
        }
        return List.copyOf(offered);
    }
}
