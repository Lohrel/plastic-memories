package dev.lohrel.plasticmemories.conversation;

import java.util.List;
import java.util.Set;

/** Finds the one nearby NPC whose name matches (case-insensitive). Two matches is an error, not a guess. */
public final class NpcTargetResolver {
    /** Whose entities can be talked to: our own NPC (ADR 015), and MCA's villagers while they last. */
    public static final Set<String> NPC_NAMESPACES = Set.of("plastic_memories", "mca");
    /** Of our own entities, only the NPC is someone; anything else we add later is not. */
    public static final String OUR_NPC = "plastic_memories:npc";

    /** Whether an entity type, by its registry id, is someone to talk to. */
    public static boolean talkable(String entityTypeId) {
        String namespace = entityTypeId.substring(0, Math.max(0, entityTypeId.indexOf(':')));
        return "mca".equals(namespace) || OUR_NPC.equals(entityTypeId);
    }

    private NpcTargetResolver() {
    }

    public static NpcTargetResolution resolve(String requestedName, List<NpcCandidate> candidates, double maxDistance) {
        double maxDistanceSquared = maxDistance * maxDistance;
        var matches = candidates.stream()
                .filter(candidate -> NPC_NAMESPACES.contains(candidate.namespace()))
                .filter(candidate -> candidate.distanceSquared() <= maxDistanceSquared)
                .filter(candidate -> candidate.name().equalsIgnoreCase(requestedName))
                .toList();
        if (matches.isEmpty()) {
            return NpcTargetResolution.notFound();
        }
        if (matches.size() > 1) {
            return NpcTargetResolution.ambiguous();
        }
        NpcCandidate match = matches.getFirst();
        return NpcTargetResolution.found(new ConversationTarget(match.npcId(), match.name()));
    }
}
