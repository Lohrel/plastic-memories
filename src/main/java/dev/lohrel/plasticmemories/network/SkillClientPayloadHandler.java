package dev.lohrel.plasticmemories.network;

import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class SkillClientPayloadHandler {
    private SkillClientPayloadHandler() {
    }

    public static void handle(SkillResultPayload payload, IPayloadContext context) {
        messageFor(payload).ifPresent(message ->
                context.player().displayClientMessage(Component.literal(message), false));
    }

    /**
     * The NPC doing the skill is the message; the words are for someone working on the mod, or for
     * a player who typed the request as a command and is waiting to hear how it went.
     */
    static Optional<String> messageFor(SkillResultPayload payload) {
        boolean command = DirectRequests.answers(payload.requestId(), payload.result());
        return command || DeveloperMode.enabled()
                ? Optional.of(SkillResultMessages.message(payload.skill(), payload.result()))
                : Optional.empty();
    }
}
