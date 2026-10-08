package dev.lohrel.plasticmemories.decision;

import java.util.Objects;

/**
 * What the server did with a skill request, as the NPC's reply needs it (ADR 014): the reply is
 * written from this, not from what the NPC meant to do.
 *
 * @param reason for FAILED, why, as she would put it ("there is no furnace nearby"); for STARTED or DONE,
 *               anything she should know about it ("there are only 8 apples to bring"); otherwise empty
 */
public record ServerAnswer(Kind kind, String reason) {
    public enum Kind {
        /** The task is under way. */
        STARTED,
        /** Done at once (a wave, a hug) or already over. */
        DONE,
        /** It could not be done; the reason says why. */
        FAILED,
        /** The server did not answer in time: nothing may be claimed either way. */
        NO_ANSWER
    }

    public ServerAnswer {
        Objects.requireNonNull(kind, "kind");
        reason = reason == null ? "" : reason;
    }

    public static ServerAnswer started() {
        return started("");
    }

    public static ServerAnswer started(String note) {
        return new ServerAnswer(Kind.STARTED, note);
    }

    public static ServerAnswer done() {
        return done("");
    }

    public static ServerAnswer done(String note) {
        return new ServerAnswer(Kind.DONE, note);
    }

    public static ServerAnswer failed(String reason) {
        return new ServerAnswer(Kind.FAILED, reason);
    }

    public static ServerAnswer noAnswer() {
        return new ServerAnswer(Kind.NO_ANSWER, "");
    }
}
