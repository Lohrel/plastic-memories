package dev.lohrel.plasticmemories.home;

import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;

/**
 * The homes shown to a player holding the Home Deed, drawn as boxes: their own and those they belong to, and
 * for an operator, any nearby. Nobody else's: where a home's rooms are is its people's to know.
 */
public final class HomeOutlines {
    /** A home's box and its areas', as drawn. */
    /** @param shower where she stands to shower, when marked (ADR 034 §3) */
    public record Outline(UUID homeId, HomeBox bounds, Map<HomeArea, List<HomeBox>> areas, Optional<BlockPos> shower) {
        public Outline {
            areas = Map.copyOf(areas);
            shower = shower == null ? Optional.empty() : shower;
        }

        public Outline(UUID homeId, HomeBox bounds, Map<HomeArea, List<HomeBox>> areas) {
            this(homeId, bounds, areas, Optional.empty());
        }
    }

    /** Twice what one owner may have: enough for a member of a friend's homes too, and a bound on the packet. */
    public static final int MAX_HOMES = 16;
    /** How near another's home must be for an operator to see it: the homes around them, not the world's. */
    static final int OPERATOR_RANGE = 128;

    private HomeOutlines() {
    }

    public static List<Outline> visibleTo(Collection<Home> homes, UUID player, boolean operator, String dimension,
                                          BlockPos at) {
        return homes.stream()
                .filter(home -> home.dimension().equals(dimension))
                .filter(home -> home.belongs(player) || operator && distanceSquared(home, at) <= (long) OPERATOR_RANGE * OPERATOR_RANGE)
                .sorted(Comparator.comparingLong(home -> distanceSquared(home, at)))
                .limit(MAX_HOMES)
                .map(HomeOutlines::outline)
                .toList();
    }

    private static Outline outline(Home home) {
        Map<HomeArea, List<HomeBox>> areas = new EnumMap<>(HomeArea.class);
        for (HomeArea area : HomeArea.values()) {
            if (!home.boxes(area).isEmpty()) {
                areas.put(area, home.boxes(area));
            }
        }
        return new Outline(home.id(), home.bounds(), areas, home.shower());
    }

    private static long distanceSquared(Home home, BlockPos at) {
        BlockPos min = home.bounds().min();
        BlockPos max = home.bounds().max();
        long dx = (min.getX() + max.getX()) / 2 - at.getX();
        long dy = (min.getY() + max.getY()) / 2 - at.getY();
        long dz = (min.getZ() + max.getZ()) / 2 - at.getZ();
        return dx * dx + dy * dy + dz * dz;
    }
}
