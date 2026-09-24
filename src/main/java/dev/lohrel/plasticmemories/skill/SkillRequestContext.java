package dev.lohrel.plasticmemories.skill;

/**
 * @param interrupting a request that ends or glances past what the NPC is doing for this player
 *                     ("wait here", "look at me", or anything asked of an NPC keeping them
 *                     company). Answered while the NPC is busy or on its own cooldown.
 * @param urgent       "stop": answered even inside the player's own cooldown, because a stop
 *                     that is refused is a trap.
 * @param reach        how far away, in blocks, the player may be for this request (SkillReach)
 */
public record SkillRequestContext(
        boolean supportedNpc,
        boolean validNpc,
        boolean busy,
        double distanceSquared,
        boolean interrupting,
        boolean urgent,
        double reach) {
}
