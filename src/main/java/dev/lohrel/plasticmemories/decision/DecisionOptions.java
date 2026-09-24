package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.ArrayList;
import java.util.List;

/**
 * Which skills to put in front of the decision engine.
 *
 * <p>Every skill the NPC could do is offered, in order. The model answers over a fixed number of
 * slots and cuts the list to fit on its own side. With the category stage in front, the list it
 * sees has already been narrowed to one kind of skill and fits, so cutting it here, before the
 * narrowing, would drop skills for nothing. Without that stage, the skills at the end of the order
 * below are the ones left out. An earlier version narrowed the list by matching
 * English trigger phrases, which quietly made the mod monolingual: a player asking for a hug in
 * Portuguese never had HUG on the list to be chosen.
 *
 * <p>The order below only decides who loses a slot when a single-stage engine gets more skills than
 * it has slots, so the everyday ones come first.
 */
public final class DecisionOptions {
    /** Everyday skills first: a player asks for food or company far more often than for a dance. */
    private static final List<SkillId> PRIORITY = List.of(
            SkillId.GIVE_FOOD,
            SkillId.COOK,
            SkillId.CHOP,
            SkillId.FISH,
            SkillId.FOLLOW,
            SkillId.WAIT,
            SkillId.STOP,
            SkillId.FACE_PLAYER,
            SkillId.LOOK_THERE,
            SkillId.SHOW_ME,
            SkillId.WAVE,
            SkillId.SHOW_MOOD,
            SkillId.HUG,
            SkillId.SIT,
            SkillId.DANCE,
            SkillId.KISS,
            SkillId.PUNCH_PLAYER,
            SkillId.SHARE_MEAL,
            SkillId.WATCH_SKY,
            SkillId.PET_ANIMAL,
            SkillId.BATH);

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
            if (allowed.contains(skill)) {
                offered.add(skill);
            }
        }
        // Anything new that nobody has placed in the order yet still gets a chance.
        for (SkillId skill : allowed) {
            if (!offered.contains(skill)) {
                offered.add(skill);
            }
        }
        return List.copyOf(offered);
    }
}
