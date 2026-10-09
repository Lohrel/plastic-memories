package dev.lohrel.plasticmemories.skill;

import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.npc.HomeContents;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * Reads which item and how many the player asked her to bring (ADR 025, 026), on the client: among what
 * she knows is there (what she carries and, for each area of her home, the things whose kind belongs in
 * it; food in the kitchen only), and among all the game's items for a name said in full, which the
 * server then looks for. The item by {@link ItemAsked} until v15's item question; the count by
 * {@link AmountAsked}.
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

        /** Every item this game knows, by id. */
        List<String> everyItem();

        /** A block things are kept in or worked at, a chest or a furnace: said as where, not what. */
        boolean place(String itemId);

        /** Every item that can be named, its names worked out once; a catalogue may keep this list. */
        default List<ItemAsked.Candidate> everyCandidate() {
            List<ItemAsked.Candidate> everything = new ArrayList<>();
            for (String itemId : everyItem()) {
                List<String> names = names(itemId);
                if (!names.isEmpty() && ItemOrder.fits(itemId)) {
                    everything.add(new ItemAsked.Candidate(itemId, names, 0));
                }
            }
            return everything;
        }
    }

    private ItemOrders() {
    }

    /** Empty for a skill that fetches nothing. Pure: a catalogue that keeps its lists may be read off thread. */
    public static Optional<Fetching> read(SkillId skill, String message, HomeContents home, Catalogue game) {
        if (skill != SkillId.GIVE_FOOD && skill != SkillId.FETCH_ITEM) {
            return Optional.empty();
        }
        boolean food = skill == SkillId.GIVE_FOOD;
        Map<String, Integer> there = there(home, game, food);
        List<ItemAsked.Candidate> known = new ArrayList<>();
        there.forEach((itemId, count) -> {
            List<String> names = game.names(itemId);
            if (!names.isEmpty() && ItemOrder.fits(itemId)) {
                known.add(new ItemAsked.Candidate(itemId, names, count));
            }
        });
        OptionalInt said = AmountAsked.in(message);
        // A name said in full first, among all the game's items as among hers; else the item she knows of
        // whose name was said in part ("some iron": the ingots she has the most of). A name she was not
        // told of replaces one she knows of only when it holds the words that matched and says more:
        // "a golden apple" over her apples; never "light" over her iron in "light the way and bring me
        // iron", nor "stone" over her stone pickaxe in "my stone pick".
        Optional<ItemAsked.Match> knownBest = ItemAsked.in(message, known)
                .flatMap(itemId -> ItemAsked.matches(message, known).stream()
                        .filter(match -> match.itemId().equals(itemId)).findFirst());
        Optional<ItemAsked.Match> named = named(message, known, there, game, food);
        Optional<String> chosen;
        if (named.isPresent() && (knownBest.isEmpty() || there.containsKey(named.get().itemId())
                || named.get().words().size() > knownBest.get().said().size()
                && named.get().words().containsAll(knownBest.get().said()))) {
            chosen = Optional.of(named.get().itemId());
        } else {
            chosen = knownBest.map(ItemAsked.Match::itemId);
        }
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
        // Nothing named that she could look for: the client asks which rather than sending anything.
        return Optional.of(new Fetching(Optional.empty(), "", Optional.empty(), said.orElse(SOME), said.isPresent()));
    }

    /**
     * The one item named in full, whether she knows it is there or not: the fullest name said, two equally
     * full ones being none (the player's to say which). A place ("from the chest") is where, not what, once
     * anything else is named even in part, and so is whatever only it accounts for. Other words that are
     * part of some item's name stand in its way only when they say more than its whole name: in a modpack
     * nearly every word is ("diamonds, honey", "iron ingots to make a bucket").
     */
    private static Optional<ItemAsked.Match> named(String message, List<ItemAsked.Candidate> known,
                                                   Map<String, Integer> there, Catalogue game, boolean food) {
        List<ItemAsked.Candidate> candidates = new ArrayList<>(known);
        for (ItemAsked.Candidate candidate : game.everyCandidate()) {
            if (!there.containsKey(candidate.itemId()) && (!food || game.area(candidate.itemId()) == HomeArea.KITCHEN)) {
                candidates.add(candidate);
            }
        }
        List<ItemAsked.Match> matches = ItemAsked.matches(message, candidates);
        Set<String> where = new HashSet<>();
        for (ItemAsked.Match place : matches) {
            if (game.place(place.itemId()) && matches.stream().anyMatch(other -> !game.place(other.itemId())
                    && !place.words().containsAll(other.said()))) {
                where.addAll(place.words());
            }
        }
        List<ItemAsked.Match> what = matches.stream()
                .filter(match -> !(game.place(match.itemId()) && where.containsAll(match.words())))
                .filter(match -> !where.containsAll(match.said()))
                .toList();
        int fullest = what.stream().filter(ItemAsked.Match::complete).mapToInt(match -> match.words().size()).max()
                .orElse(0);
        List<ItemAsked.Match> best = what.stream()
                .filter(match -> match.complete() && match.words().size() == fullest)
                .toList();
        if (best.size() != 1) {
            return Optional.empty();
        }
        ItemAsked.Match winner = best.get(0);
        boolean outsaid = what.stream().anyMatch(match -> match.said().size() > winner.words().size());
        return outsaid ? Optional.empty() : Optional.of(winner);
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
