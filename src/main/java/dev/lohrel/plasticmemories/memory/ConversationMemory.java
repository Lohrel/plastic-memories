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
        return append(new ConversationTurn(playerMessage, npcReply, time));
    }

    /** What she said when nobody had spoken, about what happened (ADR 036 §2). */
    public ConversationMemory appendWorld(String happened, String npcReply, Optional<TurnTime> time) {
        return append(new ConversationTurn(happened, npcReply, time, true));
    }

    private ConversationMemory append(ConversationTurn turn) {
        ArrayList<ConversationTurn> updated = new ArrayList<>(turns);
        updated.add(turn);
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
