package dev.lohrel.plasticmemories.network;

import java.util.Optional;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class SkillClientPayloadHandler {
    /** Something in the world to fix, which only the player can: told to everyone, with how to fix it. */
    private static final Set<SkillResultCode> SETUP = Set.of(SkillResultCode.NO_CONTAINER, SkillResultCode.NO_FURNACE,
            SkillResultCode.KITCHEN_NOT_MARKED, SkillResultCode.STORAGE_NOT_MARKED, SkillResultCode.BEDROOM_NOT_MARKED);

    private SkillClientPayloadHandler() {
    }

    public static void handle(SkillResultPayload payload, IPayloadContext context) {
        settle(payload);
        messageFor(payload).ifPresent(message ->
                context.player().displayClientMessage(Component.literal(message), false));
    }

    /**
     * Hands the first answer for a request to the reply waiting on it (ADR 014), matched by NPC and
     * request id. Later answers for the same request (the task ending) find nobody waiting.
     */
    static void settle(SkillResultPayload payload) {
        if (PendingNpcRequests.SKILL_RESULTS.complete(payload.npcId(), payload.requestId(), payload)) {
            SkillAftermath.answered(payload.npcId(), payload.requestId(), payload.result());
        } else {
            // Nobody waiting: the task ended after its reply. Worth telling her next time.
            SkillAftermath.record(payload.npcId(), payload.requestId(), payload.result(), payload.amount());
        }
    }

    /**
     * The NPC doing the skill is the message; the words are for someone working on the mod, or for
     * a player who typed the request as a command and is waiting to hear how it went.
     */
    static Optional<String> messageFor(SkillResultPayload payload) {
        boolean command = DirectRequests.answers(payload.requestId(), payload.result());
        return command || DeveloperMode.enabled() || SETUP.contains(payload.result())
                ? Optional.of(SkillResultMessages.message(payload.skill(), payload.result()))
                : Optional.empty();
    }
}
