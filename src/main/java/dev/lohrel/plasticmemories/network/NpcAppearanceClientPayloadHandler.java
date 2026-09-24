package dev.lohrel.plasticmemories.network;

import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Hands the server's answer about an NPC's look to whoever asked for it (the editor, or its Save). */
public final class NpcAppearanceClientPayloadHandler {
    private NpcAppearanceClientPayloadHandler() {
    }

    public static void handle(NpcAppearanceSnapshotPayload payload, IPayloadContext context) {
        PendingNpcRequests.APPEARANCES.complete(payload.npcId(), payload.requestId(),
                new NpcAppearanceResponse(payload.result(), payload.appearance(), payload.canEdit()));
    }
}
