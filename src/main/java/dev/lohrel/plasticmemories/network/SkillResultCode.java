package dev.lohrel.plasticmemories.network;

/** Sent over the network by ordinal: only append new values, never reorder or remove. */
public enum SkillResultCode {
    STARTED,
    SUCCESS,
    NO_FOOD,
    NO_PATH,
    NPC_BUSY,
    RATE_LIMITED,
    OUT_OF_RANGE,
    INVALID_NPC,
    UNSUPPORTED_NPC,
    UNSUPPORTED_SKILL,
    INVALID_REQUEST,
    REPLAYED,
    INVENTORY_FULL,
    PERMISSION_DENIED,
    INTERRUPTED,
    NO_CONTAINER,
    NPC_INVENTORY_FULL,
    NO_FURNACE,
    NO_FUEL,
    NOTHING_TO_COOK,
    RELATIONSHIP_TOO_LOW,
    NO_TARGET,
    /** She has no home, for what needs one (ADR 027: going home, her own bed); chests do not. */
    NO_HOME,
    /** No longer sent (ADR 027 §2: whether a chest may be opened is the server's); kept for its ordinal. */
    NOT_A_MEMBER,
    /** None of the item asked for is in its area of her home, nor on her (ADR 025). */
    NO_ITEM,
    /** The containers where it is kept are ones the asking player may not open: the server's protection. */
    CONTAINERS_PROTECTED,
    /** They may be opened, but something is in the way: a cat or a block on the lid, the far half unloaded. */
    CONTAINERS_BLOCKED,
    /** She has none of the tool it takes, an axe to chop, a rod to fish: nothing is conjured (ADR 027 §1). */
    NO_TOOL
}
