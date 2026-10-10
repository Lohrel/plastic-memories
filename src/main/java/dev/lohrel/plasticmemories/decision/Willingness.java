package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.npc.NpcMood;
import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Whether an NPC goes along with what was asked (ADR 022): only for a reason she could name. No dice
 * and no "later": asked the same thing in the same state, she answers the same way.
 */
public final class Willingness {
    /** Below this she dislikes the player enough to turn down anything but "stop". */
    private static final int DISLIKES = -50;
    /** At or below this she does not answer at all. */
    private static final int HATES = -80;
    /** Work this heavy (a skill's effort, 0 to 1) is what a tired or foul-tempered NPC turns down. */
    private static final double HEAVY_WORK = 0.5;
    private static final int WORN_OUT = 20;

    private Willingness() {
    }

    public static DecisionAnswer<Compliance> of(NpcState state, SkillId asked) {
        Compliance compliance = asked == SkillId.NONE || asked == SkillId.STOP ? Compliance.OBEY
                : state.relationship() <= HATES ? Compliance.IGNORE
                : reasons(state, asked).isEmpty() ? Compliance.OBEY
                : Compliance.REFUSE;
        return new DecisionAnswer<>(compliance, Map.of(compliance, 1.0), 1.0);
    }

    /** Why she turns this down, in words the dialogue model is given; empty when she does not. */
    public static List<String> reasons(NpcState state, SkillId asked) {
        List<String> reasons = new ArrayList<>();
        if (asked == SkillId.NONE || asked == SkillId.STOP) {
            return reasons;
        }
        if (state.relationship() < DISLIKES) {
            reasons.add("you dislike this player");
        } else if (!asked.allowedAt(state.relationship())) {
            reasons.add("you are not close enough to this player for that");
        }
        if (asked.effort() >= HEAVY_WORK) {
            if (state.mood().score() <= NpcMood.ANNOYED.score()) {
                reasons.add("you are in a foul mood");
            }
            if (state.energy() < WORN_OUT) {
                reasons.add("you are worn out");
            }
            // A player too hungry to sprint does not take on hard work before eating (ADR 027 §5); cooking
            // is how she would eat.
            if (state.hungry() && asked != SkillId.COOK) {
                reasons.add(state.starving() ? "you are starving" : "you are too hungry for hard work");
            }
        }
        return reasons;
    }
}
