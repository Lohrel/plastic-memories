package dev.lohrel.plasticmemories.network;

import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client side of the home outlines: kept for the renderer to pick up. */
public final class HomeOutlinesClientPayloadHandler {
    private HomeOutlinesClientPayloadHandler() {
    }

    public static void handle(HomeOutlinesPayload payload, IPayloadContext context) {
        HomeOutlinesInbox.received(payload.dimension(), payload.outlines(), System.nanoTime());
    }
}
