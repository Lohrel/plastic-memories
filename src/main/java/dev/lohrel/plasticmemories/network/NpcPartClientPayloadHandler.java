package dev.lohrel.plasticmemories.network;

import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Hands the server's answers about drawn parts to the client: upload results and fetched parts. */
public final class NpcPartClientPayloadHandler {
    private NpcPartClientPayloadHandler() {
    }

    public static void handleUploadResult(NpcPartUploadResultPayload payload, IPayloadContext context) {
        PendingNpcRequests.PART_UPLOADS.complete(payload.npcId(), payload.requestId(), payload);
    }

    public static void handleData(NpcPartDataPayload payload, IPayloadContext context) {
        NpcPartInbox.record(payload);
    }
}
