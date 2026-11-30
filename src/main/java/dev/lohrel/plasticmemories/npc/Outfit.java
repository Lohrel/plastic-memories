package dev.lohrel.plasticmemories.npc;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * What one occasion's slots hold (ADR 032 §2): a part, nothing, or {@link #AS_EVERYDAY}. Only slots that
 * hold something are kept, so two outfits that look the same are equal.
 */
public record Outfit(Map<OutfitSlot, String> parts) {
    /** In any outfit but Everyday: wear what Everyday has in this slot. */
    public static final String AS_EVERYDAY = "=";
    public static final Outfit EMPTY = new Outfit(Map.of());

    public Outfit {
        EnumMap<OutfitSlot, String> kept = new EnumMap<>(OutfitSlot.class);
        if (parts != null) {
            for (Map.Entry<OutfitSlot, String> entry : parts.entrySet()) {
                OutfitSlot slot = entry.getKey();
                if (slot == null) {
                    continue;
                }
                String part = entry.getValue();
                String checked = AS_EVERYDAY.equals(part) ? part : AppearanceParts.known(slot.builtIn, part);
                if (!checked.isEmpty()) {
                    kept.put(slot, checked);
                }
            }
        }
        parts = Collections.unmodifiableMap(kept);
    }

    /** The part in the slot, {@link #AS_EVERYDAY}, or empty for nothing. */
    public String get(OutfitSlot slot) {
        return parts.getOrDefault(slot, "");
    }

    public Outfit with(OutfitSlot slot, String part) {
        EnumMap<OutfitSlot, String> next = new EnumMap<>(OutfitSlot.class);
        next.putAll(parts);
        next.put(slot, part == null ? "" : part);
        return new Outfit(next);
    }

    /** Every "as everyday" slot filled from {@code everyday}: what is actually worn. */
    Outfit over(Outfit everyday) {
        EnumMap<OutfitSlot, String> worn = new EnumMap<>(OutfitSlot.class);
        for (OutfitSlot slot : OutfitSlot.values()) {
            String part = get(slot);
            worn.put(slot, AS_EVERYDAY.equals(part) ? everyday.get(slot) : part);
        }
        return new Outfit(worn);
    }

    /** "As everyday" means nothing in Everyday itself: those slots are dropped. */
    Outfit withoutAsEveryday() {
        return over(EMPTY);
    }
}
