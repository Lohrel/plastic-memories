package dev.lohrel.plasticmemories.entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;

/**
 * How an NPC feels about each player, from -100 to 100, saved with the NPC. It fills the
 * relationship in NpcState that MCA's hearts used to (ADR 015); a fuller relationship engine is a
 * later decision, and would change these numbers, not where they live.
 */
public final class NpcRelationships {
    private static final int MIN = -100;
    private static final int MAX = 100;

    private final Map<UUID, Integer> scores = new HashMap<>();
    /** Entries this build cannot read, saved back as they were so a newer build does not lose them. */
    private final CompoundTag unreadable = new CompoundTag();

    /** Zero for anyone never met: a stranger, neither liked nor disliked. */
    public int with(UUID player) {
        return scores.getOrDefault(player, 0);
    }

    public void change(UUID player, int amount) {
        scores.put(player, Math.clamp((long) with(player) + amount, MIN, MAX));
    }

    public CompoundTag save() {
        CompoundTag tag = unreadable.copy();
        scores.forEach((player, score) -> tag.putInt(player.toString(), score));
        return tag;
    }

    /** Anything unreadable is kept aside and saved back, rather than failing the NPC's whole save. */
    public static NpcRelationships load(CompoundTag tag) {
        NpcRelationships relationships = new NpcRelationships();
        for (String key : tag.getAllKeys()) {
            if (!tag.contains(key, Tag.TAG_INT)) {
                relationships.unreadable.put(key, tag.get(key).copy());
                continue;
            }
            try {
                relationships.scores.put(UUID.fromString(key), Math.clamp(tag.getInt(key), MIN, MAX));
            } catch (IllegalArgumentException notAPlayer) {
                // Not a UUID: from a hand edit, or a future format.
                relationships.unreadable.put(key, tag.get(key).copy());
            }
        }
        return relationships;
    }
}
