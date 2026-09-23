package dev.lohrel.plasticmemories.network;

import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client side of "something is hunting this NPC": leaves it for the client tick to pick up. */
public final class NpcDangerClientPayloadHandler {
    private NpcDangerClientPayloadHandler() {
    }

    public static void handle(NpcDangerPayload payload, IPayloadContext context) {
        NpcDangerInbox.record(payload.npcId(), payload.attacker());
    }
}
