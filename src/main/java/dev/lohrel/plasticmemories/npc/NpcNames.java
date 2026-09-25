package dev.lohrel.plasticmemories.npc;

import java.util.Optional;

/** What an NPC may be called: the name a player gives her, as the server accepts it. */
public final class NpcNames {
    public static final int MAX_LENGTH = 32;

    private NpcNames() {
    }

    /**
     * The name, trimmed; empty when it is blank, too long, or carries formatting codes, control
     * characters or invisible ones (a right-to-left override can make a name tag read as another).
     */
    public static Optional<String> clean(String name) {
        if (name == null) {
            return Optional.empty();
        }
        String trimmed = name.strip();
        boolean plain = trimmed.chars().noneMatch(character -> character == '§' || Character.isISOControl(character)
                || Character.getType(character) == Character.FORMAT);
        return !trimmed.isEmpty() && trimmed.length() <= MAX_LENGTH && plain ? Optional.of(trimmed) : Optional.empty();
    }
}
