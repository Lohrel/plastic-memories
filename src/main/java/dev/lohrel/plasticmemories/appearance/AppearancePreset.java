package dev.lohrel.plasticmemories.appearance;

import dev.lohrel.plasticmemories.npc.NpcAppearance;

/** A look saved under a name on the player's computer (ADR 018). */
public record AppearancePreset(String name, NpcAppearance look) {
}
