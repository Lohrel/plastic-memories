package dev.lohrel.plasticmemories.npc;

import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The tags her reply may end with, one each, such as {@code {nod}} (ADR 031): ADR 024's thirty-three
 * gestures. Some are skills (a hug, a dance): she may start those herself, when she is free and
 * willing, and the server checks them like any request (ReplyAction). Most play no animation yet.
 */
public enum ReplyGesture {
    // Greeting and respect.
    WAVE(SkillId.WAVE), BOW(SkillId.BOW), SALUTE, KNEEL, BECKON, POINT,
    // Yes, no, unsure.
    NOD, SHAKE_HEAD, SHRUG, THINK, SCRATCH_HEAD,
    // Joy and play.
    LAUGH, CLAP, JUMP, CHEER, TWIRL, THUMBS_UP, HIGH_FIVE, WINK,
    // Sad, tired, cross.
    SIGH, YAWN, CRY, HIDE_FACE, CROSS_ARMS, HANDS_ON_HIPS, STOMP, FACEPALM,
    // Affection, with the player: patting a head has no skill yet.
    HUG(SkillId.HUG), KISS(SkillId.KISS), HOLD_HANDS(SkillId.HOLD_HANDS), PAT_HEAD,
    // Activities.
    DANCE(SkillId.DANCE), SING(SkillId.SING);

    private final Optional<SkillId> action;

    ReplyGesture() {
        this.action = Optional.empty();
    }

    ReplyGesture(SkillId action) {
        this.action = Optional.of(action);
    }

    /** The skill this tag is, if any; whether it can run is the skill's own business. */
    public Optional<SkillId> action() {
        return action;
    }

    /** How the reply writes it: lower case, words joined by hyphens. */
    public String tag() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** Spaces and underscores are read as hyphens, and case is ignored: models vary in both. */
    public static Optional<ReplyGesture> fromTag(String tag) {
        String normalized = tag.strip().toLowerCase(Locale.ROOT).replace(' ', '-').replace('_', '-');
        return Arrays.stream(values()).filter(gesture -> gesture.tag().equals(normalized)).findFirst();
    }

    /** Every tag, braced, for the reply rules. */
    public static String promptList() {
        return promptList(Arrays.asList(values()));
    }

    /** These tags, braced, for the reply rules. */
    public static String promptList(List<ReplyGesture> gestures) {
        return gestures.stream().map(gesture -> "{" + gesture.tag() + "}").collect(Collectors.joining(" "));
    }

    /** The gestures that are no skill: what is offered when nothing says which actions she could start. */
    public static List<ReplyGesture> withoutActions() {
        return Arrays.stream(values()).filter(gesture -> gesture.action().isEmpty()).toList();
    }
}
