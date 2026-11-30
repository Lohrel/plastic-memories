package dev.lohrel.plasticmemories.memory;

import java.util.Objects;
import java.util.Optional;

/**
 * @param time  when it was said (ADR 029); empty for turns remembered from before times were kept
 * @param world nobody spoke: {@code playerMessage} is what happened that she spoke up about (ADR 036 §2),
 *              not the player's words
 */
public record ConversationTurn(String playerMessage, String npcReply, Optional<TurnTime> time, boolean world) {
    public static final int MAX_PLAYER_MESSAGE_LENGTH = 512;
    public static final int MAX_NPC_REPLY_LENGTH = 4_096;

    public ConversationTurn {
        Objects.requireNonNull(playerMessage, "playerMessage");
        Objects.requireNonNull(npcReply, "npcReply");
        Objects.requireNonNull(time, "time");
        if (playerMessage.isBlank() || playerMessage.length() > MAX_PLAYER_MESSAGE_LENGTH) {
            throw new IllegalArgumentException("Invalid player message.");
        }
        if (npcReply.isBlank() || npcReply.length() > MAX_NPC_REPLY_LENGTH) {
            throw new IllegalArgumentException("Invalid NPC reply.");
        }
    }

    public ConversationTurn(String playerMessage, String npcReply, Optional<TurnTime> time) {
        this(playerMessage, npcReply, time, false);
    }

    public ConversationTurn(String playerMessage, String npcReply) {
        this(playerMessage, npcReply, Optional.empty());
    }
}
