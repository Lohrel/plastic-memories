package dev.lohrel.plasticmemories.network;

/**
 * Why a fetch brings fewer than asked, so she can say so rather than seem to hold back. Sent by ordinal:
 * only append. Unknown values read as NONE.
 */
public enum Shortfall {
    /** As many as asked, or the reason is not known. */
    NONE,
    /** She carries none, and every chest where she looks was open to her and holds no more. */
    ONLY_THERE,
    /** There are more, but no more fit in her pockets. */
    CAN_CARRY,
    /** As ONLY_THERE, counting what she carries: some of them are on her, not where she looks. */
    ALL_THERE_IS
}
