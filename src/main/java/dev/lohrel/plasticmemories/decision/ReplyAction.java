package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.npc.ReplyGesture;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Whether the tag her reply ended with starts something (ADR 031): the owner wants her free to act on
 * her own. Only a built skill, only when she is free (a hug must not drop the cooking she just agreed
 * to), and only what she would agree to if asked (ADR 022). The server checks it as any request.
 */
public final class ReplyAction {
    private ReplyAction() {
    }

    /**
     * @param thisTurn what the server did with what the player asked this turn. Anything at all rules her own
     *                 action out: an answer that came too late may still have started the task, and a hug
     *                 just given would be given twice.
     */
    public static Optional<SkillId> toStart(ReplyGesture gesture, NpcState state, Optional<ServerAnswer> thisTurn) {
        if (state.busy() || thisTurn.isPresent()) {
            return Optional.empty();
        }
        return gesture.action()
                .filter(SkillId.implemented()::contains)
                .filter(skill -> Willingness.of(state, skill).choice() == Compliance.OBEY);
    }

    /**
     * The tags she is offered this turn: every gesture that is no skill, and the skills she could start now.
     * Offered a kiss she cannot give, her words would promise one the game never shows.
     */
    public static List<ReplyGesture> offered(NpcState state, Optional<ServerAnswer> thisTurn) {
        return Arrays.stream(ReplyGesture.values())
                .filter(gesture -> gesture.action().isEmpty() || toStart(gesture, state, thisTurn).isPresent())
                .toList();
    }
}
