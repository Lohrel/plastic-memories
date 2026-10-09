package dev.lohrel.plasticmemories.skill;

import dev.lohrel.plasticmemories.home.HomeArea;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a game knows of its items, written down once (ADR 026): names, whether one of a kind, where kept.
 * Nothing in it touches the game, so it is read on any thread; the client builds one per language.
 */
public final class ItemCatalogue implements ItemOrders.Catalogue {
    public record Item(String id, List<String> names, boolean single, HomeArea area, boolean place) {
        public Item {
            names = List.copyOf(names);
        }
    }

    private final Map<String, Item> items = new LinkedHashMap<>();
    private final List<ItemAsked.Candidate> candidates = new ArrayList<>();

    public ItemCatalogue(List<Item> items) {
        for (Item item : items) {
            this.items.put(item.id(), item);
            if (!item.names().isEmpty() && ItemOrder.fits(item.id())) {
                candidates.add(new ItemAsked.Candidate(item.id(), item.names(), 0));
            }
        }
    }

    @Override
    public List<String> names(String itemId) {
        Item item = items.get(itemId);
        return item == null ? List.of() : item.names();
    }

    @Override
    public boolean single(String itemId) {
        Item item = items.get(itemId);
        return item != null && item.single();
    }

    @Override
    public HomeArea area(String itemId) {
        Item item = items.get(itemId);
        return item == null ? HomeArea.STORAGE : item.area();
    }

    @Override
    public List<String> everyItem() {
        return List.copyOf(items.keySet());
    }

    @Override
    public boolean place(String itemId) {
        Item item = items.get(itemId);
        return item != null && item.place();
    }

    @Override
    public List<ItemAsked.Candidate> everyCandidate() {
        return candidates;
    }
}
