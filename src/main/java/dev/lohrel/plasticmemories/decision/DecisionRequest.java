package dev.lohrel.plasticmemories.decision;

import dev.lohrel.plasticmemories.npc.NpcState;
import dev.lohrel.plasticmemories.skill.SkillId;
import java.util.List;
import java.util.Objects;

/**
 * What the engine decides from: the NPC's state, what the player just said, and the skills the
 * server can actually run. Nothing else; no chat history leaves the conversation for this.
 */
public record DecisionRequest(NpcState state, String playerMessage, List<SkillId> availableSkills) {
    public DecisionRequest {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(playerMessage, "playerMessage");
        availableSkills = List.copyOf(Objects.requireNonNull(availableSkills, "availableSkills"));
    }
}
