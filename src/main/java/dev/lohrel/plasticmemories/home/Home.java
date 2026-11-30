package dev.lohrel.plasticmemories.home;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;

/**
 * A home marked in the world (ADR 021): its bounds, its named areas, who it belongs to. NPCs are
 * assigned to it by their own data, not listed here. Immutable; every change returns a new home.
 *
 * <p>Positions come from players' clicks, validated here and by the server; never from a model.
 */
public record Home(UUID id, UUID owner, Set<UUID> members, String dimension, HomeBox bounds,
                   Map<HomeArea, List<HomeBox>> areas, Optional<BlockPos> shower) {
    /** @param shower where she stands to shower, in the bathroom (ADR 034 §3); marked with one click */
    public Home(UUID id, UUID owner, Set<UUID> members, String dimension, HomeBox bounds,
                Map<HomeArea, List<HomeBox>> areas) {
        this(id, owner, members, dimension, bounds, areas, Optional.empty());
    }

    /** Enough for a kitchen spread over two rooms; a limit so a save cannot grow without end. */
    public static final int MAX_BOXES_PER_AREA = 4;
    public static final int MAX_MEMBERS = 16;

    public Home {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(owner, "owner");
        Objects.requireNonNull(dimension, "dimension");
        Objects.requireNonNull(bounds, "bounds");
        if (!bounds.withinLimits()) {
            throw new IllegalArgumentException("A home is at most " + HomeBox.MAX_HORIZONTAL + " blocks across and "
                    + HomeBox.MAX_VERTICAL + " high.");
        }
        members = Set.copyOf(members);
        if (members.size() > MAX_MEMBERS) {
            throw new IllegalArgumentException("A home has at most " + MAX_MEMBERS + " members.");
        }
        EnumMap<HomeArea, List<HomeBox>> copy = new EnumMap<>(HomeArea.class);
        areas.forEach((area, boxes) -> {
            if (!boxes.isEmpty()) {
                copy.put(area, List.copyOf(boxes));
            }
        });
        List<HomeBox> all = copy.values().stream().flatMap(List::stream).toList();
        for (int i = 0; i < all.size(); i++) {
            HomeBox box = all.get(i);
            if (!bounds.contains(box)) {
                // A flat home (two floor clicks, play 2026-11-27) refuses every room marked floor to ceiling.
                throw new IllegalArgumentException(bounds.min().getY() == bounds.max().getY()
                        ? "The home is only one block tall, so no area fits inside it. Mark the home again first: "
                                + "sneak and right-click the air until it says \"Marking the home\", then click a floor "
                                + "corner and the opposite ceiling corner."
                        : "An area lies inside its home: this one reaches outside it.");
            }
            for (int j = i + 1; j < all.size(); j++) {
                if (box.overlaps(all.get(j))) {
                    throw new IllegalArgumentException("Areas do not overlap: a chest belongs to one area.");
                }
            }
        }
        copy.values().forEach(boxes -> {
            if (boxes.size() > MAX_BOXES_PER_AREA) {
                throw new IllegalArgumentException("An area has at most " + MAX_BOXES_PER_AREA + " parts.");
            }
        });
        areas = Map.copyOf(copy);
        shower = shower == null ? Optional.empty() : shower.map(BlockPos::immutable);
        if (shower.isPresent()) {
            BlockPos spot = shower.get();
            boolean inBathroom = copy.getOrDefault(HomeArea.BATHROOM, List.of()).stream()
                    .anyMatch(box -> box.contains(spot) || box.contains(spot.below()));
            if (!inBathroom) {
                throw new IllegalArgumentException("The shower goes inside the bathroom: mark the bathroom first, "
                        + "then click its floor.");
            }
        }
    }

    public static Home create(UUID id, UUID owner, String dimension, HomeBox bounds) {
        return new Home(id, owner, Set.of(), dimension, bounds, Map.of());
    }

    public boolean contains(BlockPos pos) {
        return bounds.contains(pos);
    }

    /** The area a block is in, if any: a chest in the home but in no area is not searched. */
    public Optional<HomeArea> areaAt(BlockPos pos) {
        return areas.entrySet().stream()
                .filter(entry -> entry.getValue().stream().anyMatch(box -> box.contains(pos)))
                .map(Map.Entry::getKey)
                .findFirst();
    }

    public List<HomeBox> boxes(HomeArea area) {
        return areas.getOrDefault(area, List.of());
    }

    /** The owner and its members: who is told what the home holds (whether a chest opens is the server's). */
    public boolean belongs(UUID player) {
        return owner.equals(player) || members.contains(player);
    }

    public Home withArea(HomeArea area, HomeBox box) {
        Map<HomeArea, List<HomeBox>> changed = new EnumMap<>(HomeArea.class);
        changed.putAll(areas);
        changed.put(area, Stream.concat(boxes(area).stream(), Stream.of(box)).toList());
        return new Home(id, owner, members, dimension, bounds, changed, shower);
    }

    public Home withoutArea(HomeArea area) {
        Map<HomeArea, List<HomeBox>> changed = new EnumMap<>(HomeArea.class);
        changed.putAll(areas);
        changed.remove(area);
        // The shower goes with its bathroom.
        return new Home(id, owner, members, dimension, bounds, changed,
                area == HomeArea.BATHROOM ? Optional.empty() : shower);
    }

    /** Where she stands to shower (ADR 034 §3): one per home, inside the bathroom. */
    public Home withShower(BlockPos spot) {
        return new Home(id, owner, members, dimension, bounds, areas, Optional.of(spot));
    }

    public Home withoutShower() {
        return new Home(id, owner, members, dimension, bounds, areas, Optional.empty());
    }

    public Home withMember(UUID player) {
        return new Home(id, owner, Stream.concat(members.stream(), Stream.of(player)).collect(Collectors.toSet()),
                dimension, bounds, areas, shower);
    }

    public Home withoutMember(UUID player) {
        return new Home(id, owner, members.stream().filter(member -> !member.equals(player)).collect(Collectors.toSet()),
                dimension, bounds, areas, shower);
    }
}
