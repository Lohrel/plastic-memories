package dev.lohrel.plasticmemories.home;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;

/**
 * What a click with the home deed does (ADR 021): the rules, apart from the item that carries the
 * state. Two corners make a box; the first box makes the home, the rest mark its areas. Only the
 * home's owner, or an operator, changes it. Homes never overlap, so no one can mark a home over
 * someone else's house to reach its chests.
 */
public final class HomeMarking {
    /** Enough for a house, a farm and a hut elsewhere; a limit so a world cannot fill with them. */
    public static final int MAX_HOMES_PER_OWNER = 8;
    /** How long a first sneak-click asking to delete a home waits for the second: ten seconds. */
    public static final long CONFIRM_TICKS = 200;

    private HomeMarking() {
    }

    /** What the next two corners mark. */
    public enum Target {
        HOME(null),
        KITCHEN(HomeArea.KITCHEN),
        STORAGE(HomeArea.STORAGE),
        BEDROOM(HomeArea.BEDROOM),
        BATHROOM(HomeArea.BATHROOM),
        /** Where she stands to shower, in the bathroom: one click, no corners (ADR 034 §3). */
        SHOWER(null);

        private final HomeArea area;

        Target(HomeArea area) {
            this.area = area;
        }

        public Optional<HomeArea> area() {
            return Optional.ofNullable(area);
        }

        public String label() {
            String name = name().toLowerCase(Locale.ROOT);
            return this == HOME ? "the home" : "the " + name;
        }

        Target next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    /**
     * What the deed remembers: its home, what it marks, a first corner waiting for its opposite, and
     * until when (game time) a second sneak-click inside the home deletes it; 0 when none was asked.
     */
    public record State(Optional<UUID> homeId, Target target, Optional<BlockPos> corner, Optional<String> cornerDimension,
                        long confirmUntil) {
        public static final State EMPTY = new State(Optional.empty(), Target.HOME, Optional.empty(), Optional.empty(), 0L);

        public State(Optional<UUID> homeId, Target target, Optional<BlockPos> corner, Optional<String> cornerDimension) {
            this(homeId, target, corner, cornerDimension, 0L);
        }

        /** The same, with no delete waiting: any other action cancels one. */
        public State settled() {
            return new State(homeId, target, corner, cornerDimension);
        }

        State withCorner(BlockPos pos, String dimension) {
            return new State(homeId, target, Optional.of(pos.immutable()), Optional.of(dimension));
        }

        State withoutCorner() {
            return new State(homeId, target, Optional.empty(), Optional.empty());
        }

        State boundTo(UUID home) {
            return new State(Optional.of(home), Target.HOME, Optional.empty(), Optional.empty());
        }
    }

    /**
     * The deed's next state, the home as changed or made if it was, the home deleted if one was, and
     * what to tell the player.
     */
    public record Result(State state, Optional<Home> changed, Optional<UUID> deleted, String message) {
        Result(State state, Optional<Home> changed, String message) {
            this(state, changed, Optional.empty(), message);
        }
    }

    public static boolean canManage(Home home, UUID player, boolean operator) {
        return operator || home.owner().equals(player);
    }

    /** A click whose own block is the only one that matters, as for the corner it marks. */
    static Result click(State state, BlockPos pos, String dimension, UUID player, boolean operator,
                        Optional<Home> bound, List<Home> homes, UUID newId) {
        return click(state, pos, pos, dimension, player, operator, bound, homes, newId);
    }

    /**
     * @param from the block on the side clicked from; corners stay where clicked, but a fresh deed on the
     *             floor below its home still finds it
     * @param bound the home the deed is for, as saved now, if it has one
     * @param homes every home in the world, to keep them apart and count the player's
     * @param newId the id a home made by this click gets
     */
    public static Result click(State state, BlockPos pos, BlockPos from, String dimension, UUID player,
                               boolean operator, Optional<Home> bound, List<Home> homes, UUID newId) {
        if (state.target() == Target.SHOWER) {
            return markShower(state.withoutCorner(), pos, from, dimension, player, operator, bound);
        }
        if (bound.isEmpty() && state.corner().isEmpty() && state.target() == Target.HOME) {
            // A fresh or lost deed clicked inside a home of one's own marks that home again.
            Optional<Home> inside = homes.stream()
                    .filter(home -> home.dimension().equals(dimension) && (home.contains(pos) || home.contains(from)))
                    .filter(home -> canManage(home, player, operator))
                    .findFirst();
            if (inside.isPresent()) {
                return new Result(state.boundTo(inside.get().id()), Optional.empty(), "This deed now marks your home.");
            }
        }
        if (state.corner().isEmpty() || !state.cornerDimension().equals(Optional.of(dimension))) {
            return new Result(state.withCorner(pos, dimension), Optional.empty(),
                    "First corner of " + state.target().label() + " marked. Now the opposite corner.");
        }
        State next = state.withoutCorner();
        HomeBox box = HomeBox.of(state.corner().get(), pos);
        try {
            if (state.target() == Target.HOME) {
                return warnedIfFlat(markHome(next, box, dimension, player, operator, bound, homes, newId), box);
            }
            if (bound.isEmpty()) {
                return new Result(next, Optional.empty(), "Mark the home first: its areas go inside it.");
            }
            Home home = bound.get();
            if (!canManage(home, player, operator)) {
                return new Result(next, Optional.empty(), "Only the home's owner can change it.");
            }
            if (!home.dimension().equals(dimension)) {
                return new Result(next, Optional.empty(), "This home is in another dimension.");
            }
            HomeArea area = state.target().area().orElseThrow();
            Home changed = home.withArea(area, box);
            return warnedIfFlat(new Result(next, Optional.of(changed), capitalized(state.target().label()) + " marked ("
                    + changed.boxes(area).size() + " of " + Home.MAX_BOXES_PER_AREA + " parts)."), box);
        } catch (IllegalArgumentException refused) {
            return new Result(next, Optional.empty(), refused.getMessage());
        }
    }

    /**
     * Kept, as it may be meant, but said: two floor clicks make a box a block tall, and a chest standing on
     * that floor is above it (play, 2026-11-27).
     */
    private static Result warnedIfFlat(Result marked, HomeBox box) {
        if (marked.changed().isEmpty() || box.max().getY() > box.min().getY()) {
            return marked;
        }
        return new Result(marked.state(), marked.changed(), marked.deleted(), marked.message()
                + " It is only one block tall: click a floor corner and the opposite ceiling corner.");
    }

    private static Result markHome(State next, HomeBox box, String dimension, UUID player, boolean operator,
                                   Optional<Home> bound, List<Home> homes, UUID newId) {
        UUID id = bound.map(Home::id).orElse(newId);
        boolean overlaps = homes.stream()
                .anyMatch(other -> !other.id().equals(id) && other.dimension().equals(dimension) && other.bounds().overlaps(box));
        if (overlaps) {
            return new Result(next, Optional.empty(), "That overlaps another home.");
        }
        if (bound.isEmpty()) {
            long owned = homes.stream().filter(home -> home.owner().equals(player)).count();
            if (owned >= MAX_HOMES_PER_OWNER && !operator) {
                return new Result(next, Optional.empty(), "You have " + MAX_HOMES_PER_OWNER + " homes already.");
            }
            Home made = Home.create(newId, player, dimension, box);
            return new Result(next.boundTo(newId), Optional.of(made),
                    "Home marked. Sneak and right-click the air to mark its kitchen next.");
        }
        Home home = bound.get();
        if (!canManage(home, player, operator)) {
            return new Result(next, Optional.empty(), "Only the home's owner can change it.");
        }
        if (!home.dimension().equals(dimension)) {
            return new Result(next, Optional.empty(), "This home is in another dimension.");
        }
        return new Result(next, Optional.of(new Home(home.id(), home.owner(), home.members(), dimension, box, home.areas())),
                "Home moved to the new corners.");
    }

    public static Result cycle(State state) {
        State next = new State(state.homeId(), state.target().next(), Optional.empty(), Optional.empty());
        return new Result(next, Optional.empty(), next.target() == Target.SHOWER
                ? "Marking the shower: right-click the floor where she stands to shower, inside the bathroom."
                : "Marking " + next.target().label() + ".");
    }

    /**
     * The shower (ADR 034 §3): one click on the bathroom's floor marks where she stands, the block above
     * it; marked again, it moves. One per home.
     */
    private static Result markShower(State next, BlockPos pos, BlockPos from, String dimension, UUID player,
                                     boolean operator, Optional<Home> bound) {
        if (bound.isEmpty()) {
            return new Result(next, Optional.empty(), "Mark the home first: its shower goes inside it.");
        }
        Home home = bound.get();
        if (!canManage(home, player, operator)) {
            return new Result(next, Optional.empty(), "Only the home's owner can change it.");
        }
        if (!home.dimension().equals(dimension)) {
            return new Result(next, Optional.empty(), "This home is in another dimension.");
        }
        BlockPos spot = from.equals(pos) ? pos.above() : from;
        try {
            return new Result(next, Optional.of(home.withShower(spot)),
                    "Shower marked where she will stand. Sneak and right-click it to clear it.");
        } catch (IllegalArgumentException refused) {
            return new Result(next, Optional.empty(), refused.getMessage());
        }
    }

    /** A sneak-click whose own block is the one meant. */
    static Result clearAt(State state, BlockPos pos, String dimension, UUID player, boolean operator, Home home,
                          long now) {
        return clearAt(state, pos, pos, dimension, player, operator, home, now);
    }

    /**
     * A sneak-click at the home: clears the area the click points into, marked wrong to be marked again.
     * From inside the home but in no area, the first asks and the second deletes the home.
     *
     * @param from the block on the side clicked from: an area is the air of a room, and the click lands on
     *             its floor, wall or ceiling just outside it (play, 2026-11-28)
     */
    public static Result clearAt(State state, BlockPos pos, BlockPos from, String dimension, UUID player,
                                 boolean operator, Home home, long now) {
        State unchanged = state.withoutCorner();
        if (!canManage(home, player, operator)) {
            return new Result(unchanged, Optional.empty(), "Only the home's owner can change it.");
        }
        if (!home.dimension().equals(dimension)) {
            return new Result(unchanged, Optional.empty(), "This home is in another dimension.");
        }
        if (home.shower().filter(spot -> spot.equals(pos) || spot.equals(from) || spot.below().equals(pos)).isPresent()) {
            return new Result(unchanged, Optional.of(home.withoutShower()), "The shower cleared.");
        }
        Optional<HomeArea> area = home.areaAt(from).or(() -> home.areaAt(pos));
        if (area.isPresent()) {
            return new Result(unchanged, Optional.of(home.withoutArea(area.get())),
                    capitalized("the " + area.get().name().toLowerCase(Locale.ROOT)) + " cleared.");
        }
        if (!home.contains(pos) && !home.contains(from)) {
            return new Result(unchanged, Optional.empty(), "That block is not in this home.");
        }
        if (!home.contains(from)) {
            // The outer wall from the garden: a near miss from outside never starts a delete.
            return new Result(unchanged, Optional.empty(),
                    "Sneak and right-click from inside the home to clear an area, or to delete the home.");
        }
        if (state.confirmUntil() > 0 && now <= state.confirmUntil()) {
            return new Result(State.EMPTY, Optional.empty(), Optional.of(home.id()),
                    "Home deleted. Whoever lived there has no home now.");
        }
        return new Result(new State(state.homeId(), state.target(), Optional.empty(), Optional.empty(), now + CONFIRM_TICKS),
                Optional.empty(), "That is in no area. Sneak and right-click again within ten seconds to delete the "
                        + "whole home.");
    }

    private static String capitalized(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }
}
