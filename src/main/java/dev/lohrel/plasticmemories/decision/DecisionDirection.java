package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.List;
import java.util.Optional;

/**
 * Turns a decision into the plain sentence the dialogue model is told (ADR 011). The model is never
 * asked to choose anything, and never sees a skill name it could copy into its reply: it is told
 * what its character has already decided, and writes the line.
 */
public final class DecisionDirection {
    private DecisionDirection() {
    }

    /**
     * @param implemented whether the server can actually run the skill; when it cannot, the NPC
     *                    says so in character rather than silently doing nothing
     */
    public static String describe(DecisionResult decision, NpcState state, boolean implemented) {
        return describe(decision, state, implemented, "");
    }

    /**
     * @param scene what the NPC can see that the skill is about ("the player is pointing at a
     *              creeper"), or empty. Only said when the NPC is doing it: that is when it matters.
     */
    public static String describe(DecisionResult decision, NpcState state, boolean implemented, String scene) {
        return describe(decision, state, implemented, scene, Optional.empty());
    }

    /**
     * @param server what the server did with the request (ADR 014), when one was sent: the reply
     *               follows it, so she never promises something she is not doing. Empty keeps the
     *               decision's own reading, for when nothing was asked of the server.
     */
    public static String describe(DecisionResult decision, NpcState state, boolean implemented, String scene,
                                  Optional<ServerAnswer> server) {
        StringBuilder direction = new StringBuilder();
        SkillId skill = decision.intent().choice();
        // Descriptions speak of the NPC in the third person, as the models were trained; here she is
        // spoken to.
        String task = skill == SkillId.NONE ? "" : skill.description().replace("herself", "yourself");

        SkillId nearly = decision.intent().mostLikely();
        if (skill == SkillId.NONE && decision.beyond()) {
            direction.append("The player is asking for something that is beyond you: say so plainly, in your "
                    + "own words, and do not pretend to do it; do not act it out: between asterisks show at most a gesture, such as a shake of the head.");
        } else if (skill == SkillId.NONE && nearly != SkillId.NONE && SkillId.implemented().contains(nearly)
                && Willingness.of(state, nearly).choice() == Compliance.OBEY) {
            // Too unsure to act: telling her nothing was asked would leave her explaining the request away.
            direction.append("The player may be asking you to ")
                    .append(nearly.description().replace("herself", "yourself"))
                    .append(", but you are not sure; you have not started anything. Ask what they mean, or "
                            + "offer to; do not say you are doing it.");
        } else if (skill == SkillId.NONE) {
            direction.append("The player is making conversation, not asking you to do anything.");
        } else if (!implemented) {
            direction.append("The player wants you to ").append(task)
                    .append(", but that is beyond you: say so plainly, in your own words; do not act it out: between asterisks show at most a gesture, such as a shake of the head.");
        } else {
            switch (decision.compliance().choice()) {
                case OBEY -> obey(direction, task, scene, server.orElse(ServerAnswer.started()));
                case REFUSE -> direction.append("You are refusing to ").append(task)
                        .append(", and you are not going to do it. Say so; do not act it out: between asterisks show at most a gesture, such as a shake of the head.");
                case IGNORE -> direction.append("You are ignoring the player.");
            }
        }

        // Something not built is beyond her, and that is the whole story.
        List<String> reasons = decision.compliance().choice() == Compliance.OBEY || !implemented ? List.of()
                : Willingness.reasons(state, skill);
        if (!reasons.isEmpty()) {
            direction.append(" Why: ").append(String.join("; ", reasons)).append('.');
        }
        // Her hunger is hers to speak of whatever was asked (ADR 027 §1), unless it was already the reason.
        if (state.hungry() && reasons.stream().noneMatch(reason -> reason.contains("hungry") || reason.contains("starving"))) {
            direction.append(state.starving() ? " You are starving." : " You are hungry.");
        }
        tone(decision.tone().choice()).ifPresent(tone -> direction.append(' ').append(tone));
        return direction.toString();
    }

    /**
     * What happened to a task since she last spoke (ADR 014), to open the next direction: she knows
     * whether it got done, and why not if it did not.
     */
    public static String since(SkillId skill, ServerAnswer later) {
        String task = skill.description().replace("herself", "yourself");
        return switch (later.kind()) {
            case DONE -> "Since you last spoke, you finished what you set off to do: " + task + "."
                    + note(later);
            case FAILED -> "Since you last spoke, you had set off to " + task + ", but you could not: "
                    + later.reason() + ".";
            default -> "";
        };
    }

    /** Agreeing, told as what actually happened when she tried. */
    private static void obey(StringBuilder direction, String task, String scene, ServerAnswer server) {
        switch (server.kind()) {
            case STARTED -> {
                direction.append("You have agreed to ").append(task)
                        .append(", and you are already setting off to do it. Write the words of "
                                + "someone doing it: grumble about it if that is who you are, but "
                                + "do not refuse and do not say you will not.")
                        .append(note(server));
                if (!scene.isBlank()) {
                    direction.append(' ').append(scene);
                }
            }
            case DONE -> {
                direction.append("You have just done it: ").append(task)
                        .append(". Write the words of someone who did it, as they do it.")
                        .append(note(server));
                if (!scene.isBlank()) {
                    direction.append(' ').append(scene);
                }
            }
            case FAILED -> direction.append("You were willing to ").append(task)
                    .append(", and you tried, but you cannot: ").append(server.reason())
                    .append(". Say so plainly, in your own words; do not pretend you are doing it, and do not "
                            + "describe doing it or handing anything over (a gesture between asterisks is fine).");
            case NO_ANSWER -> direction.append("You are willing to ").append(task)
                    .append(", but it is not settled whether you can: do not say you have started or "
                            + "that you are doing it, only that you are willing.");
        }
    }

    /** What she should know about a task that started or is done, as a sentence of its own; else empty. */
    private static String note(ServerAnswer answer) {
        if (answer.reason().isEmpty()) {
            return "";
        }
        String note = answer.reason();
        return " " + Character.toUpperCase(note.charAt(0)) + note.substring(1) + ".";
    }

    private static java.util.Optional<String> tone(Tone tone) {
        return switch (tone) {
            case WARM -> java.util.Optional.of("Answer warmly.");
            case CURT -> java.util.Optional.of("Answer curtly.");
            case HOSTILE -> java.util.Optional.of("Answer with open hostility.");
            case NEUTRAL -> java.util.Optional.empty();
        };
    }
}
