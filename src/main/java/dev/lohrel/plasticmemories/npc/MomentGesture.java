package dev.lohrel.plasticmemories.npc;

import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * The gestures her reply may end with, as one tag such as {@code {nod}} (ADR 031): ADR 024's four
 * moment families. Affection and activities are left out on purpose: they start tasks, and only the
 * player's line, read by the decision models, starts a task (ADR 011). Most play no animation yet.
 */
public enum MomentGesture {
    WAVE, BOW, SALUTE, KNEEL, BECKON, POINT,
    NOD, SHAKE_HEAD, SHRUG, THINK, SCRATCH_HEAD,
    LAUGH, CLAP, JUMP, CHEER, TWIRL, THUMBS_UP, HIGH_FIVE, WINK,
    SIGH, YAWN, CRY, HIDE_FACE, CROSS_ARMS, HANDS_ON_HIPS, STOMP, FACEPALM;

    /** How the reply writes it: lower case, words joined by hyphens. */
    public String tag() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** Spaces and underscores are read as hyphens, and case is ignored: models vary in both. */
    public static Optional<MomentGesture> fromTag(String tag) {
        String normalized = tag.strip().toLowerCase(Locale.ROOT).replace(' ', '-').replace('_', '-');
        return Arrays.stream(values()).filter(gesture -> gesture.tag().equals(normalized)).findFirst();
    }

    /** Every tag, braced, for the reply rules. */
    public static String promptList() {
        return Arrays.stream(values()).map(gesture -> "{" + gesture.tag() + "}").collect(Collectors.joining(" "));
    }
}
