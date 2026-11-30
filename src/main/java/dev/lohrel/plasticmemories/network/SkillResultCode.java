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
    NO_TOOL,
    /** She has a home, but its kitchen is not marked, so she knows of no food, chest or furnace there. */
    KITCHEN_NOT_MARKED,
    /** She has a home, but its storage is not marked: where everything but food and clothes is kept. */
    STORAGE_NOT_MARKED,
    /** She has a home, but its bedroom is not marked: where armour and clothes are kept. */
    BEDROOM_NOT_MARKED,
    /** She came back with it but could not get near the player, waited, and still has it. */
    ASKER_OUT_OF_REACH,
    /**
     * Her home is more than 60 blocks off, so she did not go back for it, and there was none around her
     * (ADR 025, amended 2026-11-30).
     */
    HOME_TOO_FAR,
    /** What the player held out to her is raw or spoiled, and she is not starving: she would rather not (ADR 036 §1.4). */
    RAW_REFUSED,
    /** At home, her bathroom has no bath (shallow water) and no shower in it (ADR 034 §2.3). */
    NO_BATH,
    /** At home, but no bathroom is marked: she bathes only in her bathroom at home (ADR 034 §2). */
    BATHROOM_NOT_MARKED
}
