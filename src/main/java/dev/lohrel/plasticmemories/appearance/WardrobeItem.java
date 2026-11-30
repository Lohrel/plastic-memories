package dev.lohrel.plasticmemories.appearance;

import java.util.List;

/**
 * One of the player's own items (ADR 032 §5): it keeps its id while its name and its picture change.
 *
 * @param pixels   the drawn part's name of its picture now
 * @param replaced the pictures it had before, newest last: NPCs still wearing one of them are behind
 */
public record WardrobeItem(String id, ItemKind kind, String name, String pixels, List<String> replaced) {
    public WardrobeItem {
        replaced = List.copyOf(replaced);
    }

    /** Whether this part is this item, as it is now or as it was. */
    public boolean wears(String part) {
        return pixels.equals(part) || replaced.contains(part);
    }
}
