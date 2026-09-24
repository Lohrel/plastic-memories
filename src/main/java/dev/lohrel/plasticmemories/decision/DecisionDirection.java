package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
     * @param obstacle what stops the skill happening right now ("you have no food"), or empty. The
     *                 NPC knows this and would say it, rather than agreeing and then doing nothing.
     */
    public static String describe(DecisionResult decision, NpcState state, boolean implemented, String obstacle) {
        return describe(decision, state, implemented, obstacle, "");
    }

    /**
     * @param scene what the NPC can see that the skill is about ("the player is pointing at a
     *              creeper"), or empty. Only said when the NPC is doing it: that is when it matters.
     */
    public static String describe(DecisionResult decision, NpcState state, boolean implemented, String obstacle,
                                  String scene) {
        return describe(decision, state, implemented, obstacle, scene, Optional.empty());
    }

    /**
     * @param server what the server did with the request (ADR 014), when one was sent: the reply
     *               follows it, so she never promises something she is not doing. Empty keeps the
     *               decision's own reading, for when nothing was asked of the server.
     */
    public static String describe(DecisionResult decision, NpcState state, boolean implemented, String obstacle,
                                  String scene, Optional<ServerAnswer> server) {
        StringBuilder direction = new StringBuilder();
        SkillId skill = decision.intent().choice();
        // Descriptions speak of the NPC in the third person, as the models were trained; here she is
        // spoken to.
        String task = skill == SkillId.NONE ? "" : skill.description().replace("herself", "yourself");

        if (skill == SkillId.NONE) {
            direction.append("The player is making conversation, not asking you to do anything.");
        } else if (!implemented) {
            direction.append("The player wants you to ").append(task)
                    .append(", but that is beyond you: say so plainly, in your own words.");
        } else if (!obstacle.isBlank()) {
            direction.append("The player wants you to ").append(task)
                    .append(", but you cannot right now: ").append(obstacle)
                    .append(". Say so plainly, in your own words.");
        } else {
            switch (decision.compliance().choice()) {
                case OBEY -> obey(direction, task, scene, server.orElse(ServerAnswer.started()));
                case REFUSE -> direction.append("You are refusing to ").append(task)
                        .append(", and you are not going to do it. Say so.");
                case DELAY -> direction.append("You will ").append(task)
                        .append(", but not right now, and you are not moving yet; say when you might.");
                case IGNORE -> direction.append("You are ignoring the player.");
            }
        }

        List<String> reasons = reasons(state, decision.compliance().choice());
        if (!reasons.isEmpty()) {
            direction.append(" Why: ").append(String.join("; ", reasons)).append('.');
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
            case DONE -> "Since you last spoke, you finished what you set off to do: " + task + ".";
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
                                + "do not refuse and do not say you will not.");
                if (!scene.isBlank()) {
                    direction.append(' ').append(scene);
                }
            }
            case DONE -> {
                direction.append("You have just done it: ").append(task)
                        .append(". Write the words of someone who did it, as they do it.");
                if (!scene.isBlank()) {
                    direction.append(' ').append(scene);
                }
            }
            case FAILED -> direction.append("You were willing to ").append(task)
                    .append(", and you tried, but you cannot: ").append(server.reason())
                    .append(". Say so plainly, in your own words; do not pretend you are doing it.");
            case NO_ANSWER -> direction.append("You are willing to ").append(task)
                    .append(", but it is not settled whether you can: do not say you have started or "
                            + "that you are doing it, only that you are willing.");
        }
    }

    /** Only the reasons that actually apply, so the model is not handed a list of shrugs. */
    private static List<String> reasons(NpcState state, Compliance compliance) {
        List<String> reasons = new ArrayList<>();
        if (compliance == Compliance.OBEY) {
            return reasons;
        }
        if (state.relationship() < -20) {
            reasons.add("you dislike this player");
        } else if (state.relationship() > 50) {
            reasons.add("you are fond of this player");
        }
        if (state.mood().score() <= -50) {
            reasons.add("you are in a foul mood");
        }
        if (state.energy() < 35) {
            reasons.add("you are worn out");
        }
        state.currentActivity().ifPresent(activity ->
                reasons.add("you are already " + activity.toLowerCase(Locale.ROOT) + "ing"));
        if (state.night()) {
            reasons.add("it is dark");
        }
        return reasons;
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
