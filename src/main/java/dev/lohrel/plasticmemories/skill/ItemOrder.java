package dev.lohrel.plasticmemories.skill;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the client asks her to bring (ADR 025): an item by id and a count, as a skill request's detail
 * ("minecraft:apple 12"), or a count alone for any food ("12"). Never the player's words. The server
 * reads it strictly and checks the item against its own registry.
 *
 * @param itemId the item, or empty for any of the kind the skill fetches (food)
 */
public record ItemOrder(String itemId, int count) {
    /** As many as anyone asks for by rule ({@link AmountAsked#MAX}); she brings what she can carry. */
    public static final int MAX_COUNT = AmountAsked.MAX;
    public static final int MAX_ID_LENGTH = 96;

    private static final String ID = "[a-z0-9_.-]+:[a-z0-9_./-]+";
    private static final Pattern DETAIL = Pattern.compile("(?:(" + ID + ") )?([1-9][0-9]{0,2})");

    public ItemOrder {
        Objects.requireNonNull(itemId, "itemId");
        if (!itemId.isEmpty() && !fits(itemId)) {
            throw new IllegalArgumentException("not an item id an order can carry: " + itemId);
        }
        if (count < 1 || count > MAX_COUNT) {
            throw new IllegalArgumentException("count out of range: " + count);
        }
    }

    /**
     * Whether an order can carry this id: an item id, short enough for the packet. Ids come from the
     * server's state, which allows longer ones; an order that could not be encoded is never made.
     */
    public static boolean fits(String itemId) {
        return itemId.length() <= MAX_ID_LENGTH && itemId.matches(ID);
    }

    public static ItemOrder any(int count) {
        return new ItemOrder("", count);
    }

    public boolean anyOfKind() {
        return itemId.isEmpty();
    }

    public String detail() {
        return anyOfKind() ? Integer.toString(count) : itemId + " " + count;
    }

    public static Optional<ItemOrder> parse(String detail) {
        Matcher matcher = DETAIL.matcher(detail);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        String itemId = matcher.group(1) == null ? "" : matcher.group(1);
        int count = Integer.parseInt(matcher.group(2));
        if (!itemId.isEmpty() && !fits(itemId) || count > MAX_COUNT) {
            return Optional.empty();
        }
        return Optional.of(new ItemOrder(itemId, count));
    }
}
