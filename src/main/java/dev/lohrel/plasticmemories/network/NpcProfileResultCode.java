package dev.lohrel.plasticmemories.network;

/** Sent over the network by ordinal: only append new values, never reorder or remove. */
public enum NpcProfileResultCode {
    SUCCESS,
    INVALID_REQUEST,
    INVALID_NPC,
    OUT_OF_RANGE,
    PERMISSION_DENIED,
    RATE_LIMITED,
    REPLAYED,
    /** The world's profile data is from a newer mod version; see NpcProfilesSavedData. */
    STORAGE_READ_ONLY,
    /** A drawn part would pass the uploader's or the world's limit (ADR 018). */
    PART_LIMIT,
    /** A look uses a drawn part the world does not have (ADR 018). */
    MISSING_PART
}
