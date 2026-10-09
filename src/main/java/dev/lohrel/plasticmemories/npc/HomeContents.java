package dev.lohrel.plasticmemories.npc;

import dev.lohrel.plasticmemories.home.HomeArea;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * What she carries and what her home holds, as the server tells the player's client before each
 * message (ADR 025): items by id and count, at most so many kinds a list, the largest first. Told only
 * to the home's people; the client names the items itself.
 */
public record HomeContents(Access access, List<Stack> carried, Map<HomeArea, List<Stack>> areas) {
    /** Enough to answer "is there food?"; a limit so neither the packet nor the prompt grows. */
    public static final int MAX_KINDS = 15;

    /** Whose she is to the player asking. Sent by ordinal: only append. */
    public enum Access {
        /** Too far, or not allowed to ask: nothing is told. */
        UNKNOWN,
        /** She has no home. */
        NO_HOME,
        /** Her home is not theirs: what it holds is not told. */
        STRANGER,
        /** Their home too: all of it is told. */
        MEMBER,
        /** Her home is in another world: nothing of it is before her, and she looks around her. */
        AWAY
    }

    public record Stack(String itemId, int count) {
        public Stack {
            Objects.requireNonNull(itemId, "itemId");
            if (count <= 0) {
                throw new IllegalArgumentException("A stack has at least one item.");
            }
        }
    }

    public HomeContents {
        Objects.requireNonNull(access, "access");
        carried = largestFirst(carried);
        EnumMap<HomeArea, List<Stack>> copy = new EnumMap<>(HomeArea.class);
        areas.forEach((area, stacks) -> copy.put(area, largestFirst(stacks)));
        areas = Map.copyOf(copy);
    }

    public static HomeContents unknown() {
        return new HomeContents(Access.UNKNOWN, List.of(), Map.of());
    }

    public static List<Stack> largestFirst(List<Stack> stacks) {
        return stacks.stream()
                .sorted(Comparator.comparingInt(Stack::count).reversed().thenComparing(Stack::itemId))
                .limit(MAX_KINDS)
                .toList();
    }
}
