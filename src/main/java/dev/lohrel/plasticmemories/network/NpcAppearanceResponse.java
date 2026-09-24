package dev.lohrel.plasticmemories.network;

import dev.lohrel.plasticmemories.npc.NpcAppearance;

/** The server's answer about an NPC's look: the look, and whether this player may change it. */
public record NpcAppearanceResponse(NpcProfileResultCode result, NpcAppearance appearance, boolean canEdit) {
}
