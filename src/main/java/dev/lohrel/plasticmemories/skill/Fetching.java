package dev.lohrel.plasticmemories.skill;

import dev.lohrel.plasticmemories.home.HomeArea;
import java.util.Objects;
import java.util.Optional;

/**
 * A fetch as the client read it (ADR 025), kept on the client so her reply can say what she went for,
 * where, and how many: "there were only 8 apples". Only {@link #detail()} is sent to the server.
 *
 * @param order    what is sent; empty when nothing asked for is there, or for any food with no count said
 * @param itemName the item in the player's language, or empty when none was chosen
 * @param area     where she looks for it, when an item was chosen
 * @param asked    how many the player asked for, by rule when they said no number
 * @param countSaid whether they said a number: her reply never quotes one they did not say
 */
public record Fetching(Optional<ItemOrder> order, String itemName, Optional<HomeArea> area, int asked,
                       boolean countSaid) {
    public Fetching {
        Objects.requireNonNull(order, "order");
        Objects.requireNonNull(itemName, "itemName");
        Objects.requireNonNull(area, "area");
    }

    public String detail() {
        return order.map(ItemOrder::detail).orElse("");
    }
}
