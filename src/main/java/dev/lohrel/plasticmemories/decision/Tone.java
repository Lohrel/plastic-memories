package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.npc.NpcExpression;
import java.util.Optional;

/** How the reply should read. The dialogue model is told this; it never picks it (ADR 011). */
public enum Tone {
    WARM,
    NEUTRAL,
    CURT,
    HOSTILE;

    /** The face the NPC makes as it answers (ADR 019): a smile for warm, a frown for hostile. */
    public Optional<NpcExpression> expression() {
        return switch (this) {
            case WARM -> Optional.of(NpcExpression.HAPPY);
            case HOSTILE -> Optional.of(NpcExpression.ANGRY);
            default -> Optional.empty();
        };
    }
}
