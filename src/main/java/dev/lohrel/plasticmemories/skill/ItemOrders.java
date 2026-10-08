package dev.lohrel.plasticmemories.skill;

import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.npc.HomeContents;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;

/**
 * Reads which item and how many the player asked her to bring (ADR 025), on the client, among what
 * she knows is there: what she carries and, for each area of her home, the things whose kind belongs
 * in it (food in the kitchen only). The item by {@link ItemAsked} until v15's item question; the count
 * by {@link AmountAsked}.
 */
public final class ItemOrders {
    /** With no number said, four of anything that stacks. */
    private static final int SOME = 4;

    /** What the client's own game knows of an item. */
    public interface Catalogue {
        /** Its names, the player's language first; empty when this game does not know the item. */
        List<String> names(String itemId);

        /** A tool, weapon or piece of armour: asked for with no number, one. */
        boolean single(String itemId);

        /** Where in a home it is kept ({@link HomeArea#of}). */
        HomeArea area(String itemId);
    }

    private ItemOrders() {
    }

    /** Empty for a skill that fetches nothing. */
    public static Optional<Fetching> read(SkillId skill, String message, HomeContents home, Catalogue game) {
        if (skill != SkillId.GIVE_FOOD && skill != SkillId.FETCH_ITEM) {
            return Optional.empty();
        }
        boolean food = skill == SkillId.GIVE_FOOD;
        Map<String, Integer> there = there(home, game, food);
        List<ItemAsked.Candidate> candidates = new ArrayList<>();
        there.forEach((itemId, count) -> {
            List<String> names = game.names(itemId);
            if (!names.isEmpty() && ItemOrder.fits(itemId)) {
                candidates.add(new ItemAsked.Candidate(itemId, names, count));
            }
        });
        OptionalInt said = AmountAsked.in(message);
        Optional<String> chosen = ItemAsked.in(message, candidates);
        if (chosen.isPresent()) {
            String itemId = chosen.get();
            int asked = AmountAsked.orDefault(said, game.single(itemId));
            return Optional.of(new Fetching(Optional.of(new ItemOrder(itemId, asked)), game.names(itemId).get(0),
                    Optional.of(game.area(itemId)), asked, said.isPresent()));
        }
        if (food) {
            // "Something to eat": any food, as before; a count only if one was said.
            return Optional.of(new Fetching(said.isPresent() ? Optional.of(ItemOrder.any(said.getAsInt())) : Optional.empty(),
                    "", Optional.of(HomeArea.KITCHEN), said.orElse(SOME), said.isPresent()));
        }
        // None of it is there: the server says why (no home, not theirs, or none of it).
        return Optional.of(new Fetching(Optional.empty(), "", Optional.empty(), said.orElse(SOME), said.isPresent()));
    }

    /** What she carries, and what each area holds of the things kept there; food only, for food. */
    private static Map<String, Integer> there(HomeContents home, Catalogue game, boolean food) {
        Map<String, Integer> there = new LinkedHashMap<>();
        for (HomeContents.Stack stack : home.carried()) {
            if (!food || game.area(stack.itemId()) == HomeArea.KITCHEN) {
                there.merge(stack.itemId(), stack.count(), Integer::sum);
            }
        }
        home.areas().forEach((area, stacks) -> {
            if (food && area != HomeArea.KITCHEN) {
                return;
            }
            for (HomeContents.Stack stack : stacks) {
                if (game.area(stack.itemId()) == area) {
                    there.merge(stack.itemId(), stack.count(), Integer::sum);
                }
            }
        });
        return there;
    }
}
