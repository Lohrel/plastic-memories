package dev.lohrel.plasticmemories.server;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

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

    /**
     * For searches too wide for a box (128 blocks around is 850,000 blocks): each column looked at once,
     * at its surface, the highest block that is not leaves (under a canopy, the top of a trunk). Chunk
     * by chunk, only chunks already running, never loading or waiting for one.
     */
    static List<BlockPos> nearestOnSurface(ServerLevel level, BlockPos origin, int horizontal, int spacing,
                                           Function<BlockPos, Optional<BlockPos>> find, int limit) {
        return nearestByChunk(origin, horizontal, spacing, limit, (chunkX, chunkZ) -> {
            LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
            if (chunk == null || !level.isPositionEntityTicking(chunk.getPos().getWorldPosition())) {
                // Not there, or not running: she would freeze on arrival.
                return null;
            }
            return (x, z) -> find.apply(new BlockPos(x,
                    chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15), z));
        });
    }

    /** What one chunk's columns yield, for {@link #nearestByChunk}. */
    @FunctionalInterface
    interface Columns {
        Optional<BlockPos> find(int x, int z);
    }

    /**
     * The nearest {@code limit} things the columns within {@code horizontal} of the origin yield, nearest
     * column first, kept {@code spacing} apart. Chunks are read nearest first, and no more once none
     * left could hold anything nearer than what was found.
     *
     * @param chunks a chunk's columns by chunk coordinates, or null to skip that chunk
     */
    static List<BlockPos> nearestByChunk(BlockPos origin, int horizontal, int spacing, int limit,
                                         BiFunction<Integer, Integer, Columns> chunks) {
        int minX = origin.getX() - horizontal;
        int maxX = origin.getX() + horizontal;
        int minZ = origin.getZ() - horizontal;
        int maxZ = origin.getZ() + horizontal;
        List<ChunkPos> order = new ArrayList<>();
        for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++) {
            for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
                order.add(new ChunkPos(chunkX, chunkZ));
            }
        }
        order.sort(Comparator.comparingLong(chunk -> nearestInChunk(origin, chunk)));
        List<long[]> found = new ArrayList<>();
        List<BlockPos> kept = List.of();
        for (ChunkPos chunk : order) {
            if (kept.size() >= limit && nearestInChunk(origin, chunk) > distance(origin, kept.get(limit - 1))) {
                break;
            }
            Columns columns = chunks.apply(chunk.x, chunk.z);
            if (columns == null) {
                continue;
            }
            for (int x = Math.max(minX, chunk.getMinBlockX()); x <= Math.min(maxX, chunk.getMaxBlockX()); x++) {
                for (int z = Math.max(minZ, chunk.getMinBlockZ()); z <= Math.min(maxZ, chunk.getMaxBlockZ()); z++) {
                    long column = square(x - origin.getX()) + square(z - origin.getZ());
                    columns.find(x, z).ifPresent(position -> found.add(new long[] {column, position.asLong()}));
                }
            }
            found.sort(Comparator.comparingLong(entry -> entry[0]));
            kept = keptApart(found, spacing, limit);
        }
        return kept;
    }

    private static List<BlockPos> keptApart(List<long[]> byDistance, int spacing, int limit) {
        List<BlockPos> kept = new ArrayList<>();
        for (long[] entry : byDistance) {
            BlockPos position = BlockPos.of(entry[1]);
            if (!nearAny(position, kept, spacing)) {
                kept.add(position);
                if (kept.size() == limit) {
                    break;
                }
            }
        }
        return kept;
    }

    /** Horizontal distance, squared, from the origin to the nearest column of the chunk. */
    private static long nearestInChunk(BlockPos origin, ChunkPos chunk) {
        long dx = Math.max(0, Math.max(chunk.getMinBlockX() - origin.getX(), origin.getX() - chunk.getMaxBlockX()));
        long dz = Math.max(0, Math.max(chunk.getMinBlockZ() - origin.getZ(), origin.getZ() - chunk.getMaxBlockZ()));
        return dx * dx + dz * dz;
    }

    private static long distance(BlockPos origin, BlockPos position) {
        return square(position.getX() - origin.getX()) + square(position.getZ() - origin.getZ());
    }

    private static long square(long value) {
        return value * value;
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
