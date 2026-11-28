package dev.lohrel.plasticmemories.client.voice;

import java.util.Optional;

/**
 * One line the speech program sent (its {@code Protocol} class writes them; keep both in step). Lines
 * that are not events, such as a library's warnings, are ignored.
 */
public record HelperEvent(Kind kind, String text) {
    /** Longer than any event the program writes, so a longer line is something else. */
    static final int MAX_LINE = 512;
    /** Minecraft's chat line limit: heard text is sent as if typed. */
    static final int MAX_TEXT = 256;

    public enum Kind {
        READY("READY"),
        LISTENING("LISTENING"),
        IDLE("IDLE"),
        HEARING("HEARING"),
        WORKING("WORKING"),
        NOTHING("NOTHING"),
        /** Everything heard before the last FLUSH command has been dropped. */
        FLUSHED("FLUSHED"),
        TEXT("TEXT"),
        ERROR_MODEL("ERROR MODEL"),
        ERROR_MICROPHONE("ERROR MICROPHONE"),
        ERROR_FAILED("ERROR FAILED");

        private final String wire;

        Kind(String wire) {
            this.wire = wire;
        }
    }

    static HelperEvent of(Kind kind) {
        return new HelperEvent(kind, "");
    }

    static Optional<HelperEvent> parse(String line) {
        if (line.length() >= MAX_LINE) {
            return Optional.empty();
        }
        String stripped = line.strip();
        if (stripped.startsWith("TEXT ") || stripped.equals("TEXT")) {
            // The program cleans what it heard already; this side doesn't take its word for it.
            String text = stripped.substring(4).replaceAll("\\p{Cntrl}", " ").replaceAll("\\s+", " ").strip();
            if (text.isEmpty()) {
                return Optional.of(of(Kind.NOTHING));
            }
            return Optional.of(new HelperEvent(Kind.TEXT, text.length() > MAX_TEXT ? text.substring(0, MAX_TEXT) : text));
        }
        for (Kind kind : Kind.values()) {
            if (kind != Kind.TEXT && kind.wire.equals(stripped)) {
                return Optional.of(of(kind));
            }
        }
        return Optional.empty();
    }
}
