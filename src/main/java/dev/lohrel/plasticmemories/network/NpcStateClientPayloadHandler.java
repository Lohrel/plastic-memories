package dev.lohrel.plasticmemories.network;

import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class NpcStateClientPayloadHandler {
    private NpcStateClientPayloadHandler() {
    }

    public static void handle(NpcStatePayload payload, IPayloadContext context) {
        PendingNpcRequests.NPC_STATE.complete(payload.npcId(), payload.requestId(), payload.snapshot());
    }
}
