package dev.lohrel.plasticmemories.server;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * The nearest few blocks around a point that match, nearest first: the candidates a task then tries in
 * turn (ReachableTargets). Candidates are kept apart, so a pond or a big tree counts once rather than
 * using up every try on the same place; and the search stops as soon as it has enough. A large body
 * of water still gives several candidates along one shore; grouping connected water is left for when
 * it matters.
 */
final class BlockSearch {
    /** Every offset in a search box, nearest first, per box size: worked out once, then reused. */
    private static final Map<Long, int[][]> OFFSETS = new ConcurrentHashMap<>();

    private BlockSearch() {
    }

    /** As {@link #nearest}, looking only at loaded chunks, so a search never loads the world around her. */
    static List<BlockPos> nearestLoaded(ServerLevel level, BlockPos origin, int horizontal, int vertical, int spacing,
                                        Predicate<BlockPos> matches, int limit) {
        return nearest(origin, horizontal, vertical, spacing,
                position -> level.isLoaded(position) && matches.test(position), limit);
    }

    /**
     * @param horizontal how far to look sideways, in blocks
     * @param vertical   how far to look up and down
     * @param spacing    how far apart candidates must be, in blocks; 1 keeps every match
     * @param limit      how many to find
     */
    static List<BlockPos> nearest(BlockPos origin, int horizontal, int vertical, int spacing,
                                  Predicate<BlockPos> matches, int limit) {
        List<BlockPos> kept = new ArrayList<>();
        if (limit <= 0) {
            return kept;
        }
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int[] offset : offsets(horizontal, vertical)) {
            cursor.setWithOffset(origin, offset[0], offset[1], offset[2]);
            // The spacing first: it is the cheap test.
            if (nearAny(cursor, kept, spacing) || !matches.test(cursor)) {
                continue;
            }
            kept.add(cursor.immutable());
            if (kept.size() == limit) {
                break;
            }
        }
        return kept;
    }

    private static boolean nearAny(BlockPos position, List<BlockPos> kept, int spacing) {
        for (BlockPos other : kept) {
            if (other.distSqr(position) < (double) spacing * spacing) {
                return true;
            }
        }
        return false;
    }

    private static int[][] offsets(int horizontal, int vertical) {
        return OFFSETS.computeIfAbsent((long) horizontal << 32 | vertical, key -> {
            List<int[]> offsets = new ArrayList<>();
            for (int dy = -vertical; dy <= vertical; dy++) {
                for (int dx = -horizontal; dx <= horizontal; dx++) {
                    for (int dz = -horizontal; dz <= horizontal; dz++) {
                        offsets.add(new int[] {dx, dy, dz});
                    }
                }
            }
            int[][] sorted = offsets.toArray(int[][]::new);
            Arrays.sort(sorted, Comparator.comparingInt(o -> o[0] * o[0] + o[1] * o[1] + o[2] * o[2]));
            return sorted;
        });
    }
}
