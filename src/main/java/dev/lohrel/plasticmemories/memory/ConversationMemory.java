package dev.lohrel.plasticmemories.memory;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The recent turns with one NPC that get replayed into the prompt. Oldest turns drop off first. */
public record ConversationMemory(List<ConversationTurn> turns) {
    public static final int MAX_TURNS = 12;
    public static final int MAX_TOTAL_CHARACTERS = 24_576;

    public ConversationMemory {
        turns = List.copyOf(turns);
        if (turns.size() > MAX_TURNS || characterCount(turns) > MAX_TOTAL_CHARACTERS) {
            throw new IllegalArgumentException("Conversation memory exceeds its bounds.");
        }
    }

    public static ConversationMemory empty() {
        return new ConversationMemory(List.of());
    }

    public ConversationMemory append(String playerMessage, String npcReply) {
        return append(playerMessage, npcReply, Optional.empty());
    }

    public ConversationMemory append(String playerMessage, String npcReply, Optional<TurnTime> time) {
        ArrayList<ConversationTurn> updated = new ArrayList<>(turns);
        updated.add(new ConversationTurn(playerMessage, npcReply, time));
        while (updated.size() > MAX_TURNS || characterCount(updated) > MAX_TOTAL_CHARACTERS) {
            updated.removeFirst();
        }
        return new ConversationMemory(updated);
    }

    private static int characterCount(List<ConversationTurn> turns) {
        int total = 0;
        for (ConversationTurn turn : turns) {
            total += turn.playerMessage().length() + turn.npcReply().length();
        }
        return total;
    }
}
