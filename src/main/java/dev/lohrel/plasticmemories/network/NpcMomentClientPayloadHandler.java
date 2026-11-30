package dev.lohrel.plasticmemories.network;

import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client side of a moment she speaks up about: left for the client tick to pick up. */
public final class NpcMomentClientPayloadHandler {
    private NpcMomentClientPayloadHandler() {
    }

    public static void handle(NpcMomentPayload payload, IPayloadContext context) {
        if (payload.kind() != NpcMomentPayload.Kind.UNKNOWN) {
            NpcMomentInbox.record(payload);
        }
    }
}
