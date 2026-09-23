package dev.lohrel.plasticmemories.skill;

/**
 * @param interrupting how a player stops what they started ("wait here", "look at me"). These are
 *                     answered even when the NPC is busy or still on cooldown from the last request.
 */
public record SkillRequestContext(
        boolean supportedNpc,
        boolean validNpc,
        boolean busy,
        double distanceSquared,
        boolean interrupting) {
}
