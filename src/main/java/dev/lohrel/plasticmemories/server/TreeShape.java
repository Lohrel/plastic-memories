package dev.lohrel.plasticmemories.server;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A whole tree as the wood it is made of (ADR 021): every block of the same species joined to its
 * foot, diagonals too, so branches and wide trunks come with it. It is felled whole or not at all, so
 * nothing is ever left floating. Anything that does not look like one tree standing alone is not a
 * tree she fells: wood continuing below the foot, reaching farther than a crown spreads, touching at
 * ground level beyond a trunk (a cabin built against it), resting on the ground or a foundation away
 * from the trunk (a building its branches touch), or too much of it. Refused, it is left standing.
 */
final class TreeShape {
    /** Past this, it is a giant or someone's building: left standing, as FallingTree does. */
    static final int MAX_LOGS = 256;
    /** How far a branch may reach sideways from the foot. */
    private static final int SPREAD = 8;
    /** At ground level only the trunk, up to two blocks across; anything wider is built against it. */
    private static final int TRUNK_REACH = 1;
    /** The species families: log, bark-covered wood and stripped forms of one tree are one tree. */
    private static final List<TagKey<Block>> SPECIES = List.of(BlockTags.OAK_LOGS, BlockTags.BIRCH_LOGS,
            BlockTags.SPRUCE_LOGS, BlockTags.JUNGLE_LOGS, BlockTags.ACACIA_LOGS, BlockTags.DARK_OAK_LOGS,
            BlockTags.MANGROVE_LOGS, BlockTags.CHERRY_LOGS, BlockTags.CRIMSON_STEMS, BlockTags.WARPED_STEMS);

    /** A tree to fell: its foot, what counts as its wood, and its blocks, top first. */
    record Tree(BlockPos foot, Predicate<BlockState> wood, List<BlockPos> logs) {
    }

    private TreeShape() {
    }

    /** The tree standing on this foot, or empty when it is not one tree to fell whole. */
    static Optional<Tree> of(BlockGetter level, BlockPos foot) {
        Predicate<BlockState> wood = woodOf(level.getBlockState(foot));
        Set<BlockPos> logs = new HashSet<>();
        Deque<BlockPos> toVisit = new ArrayDeque<>(List.of(foot));
        while (!toVisit.isEmpty()) {
            BlockPos log = toVisit.pop();
            if (!logs.add(log)) {
                continue;
            }
            if (logs.size() > MAX_LOGS) {
                return Optional.empty();
            }
            for (BlockPos next : BlockPos.betweenClosed(log.offset(-1, -1, -1), log.offset(1, 1, 1))) {
                if (logs.contains(next) || !wood.test(level.getBlockState(next))) {
                    continue;
                }
                if (!withinATree(foot, next) || (!trunkAtFoot(foot, next) && standsOnGround(level, next))) {
                    return Optional.empty();
                }
                toVisit.push(next.immutable());
            }
        }
        List<BlockPos> topFirst = new ArrayList<>(logs);
        topFirst.sort((one, other) -> Integer.compare(other.getY(), one.getY()));
        return Optional.of(new Tree(foot, wood, List.copyOf(topFirst)));
    }

    /**
     * Whether a block of wood stands on the ground: on something solid that is neither wood nor leaves.
     * A tree's foot does; its branches rest on air, leaves or its own wood. Wood away from the trunk
     * that stands on the ground is a building.
     */
    static boolean standsOnGround(BlockGetter level, BlockPos wood) {
        BlockPos under = wood.below();
        BlockState below = level.getBlockState(under);
        return !below.isAir() && !below.is(BlockTags.LOGS) && !below.is(BlockTags.LEAVES)
                && below.isFaceSturdy(level, under, Direction.UP);
    }

    /** Where a tree's own wood can be, seen from its foot. */
    private static boolean withinATree(BlockPos foot, BlockPos wood) {
        int dx = Math.abs(wood.getX() - foot.getX());
        int dz = Math.abs(wood.getZ() - foot.getZ());
        if (wood.getY() < foot.getY() || dx > SPREAD || dz > SPREAD) {
            return false;
        }
        return wood.getY() > foot.getY() || trunkAtFoot(foot, wood);
    }

    /** One of the trunk's own columns, at the foot's level: up to two blocks across. */
    private static boolean trunkAtFoot(BlockPos foot, BlockPos wood) {
        return wood.getY() == foot.getY()
                && Math.abs(wood.getX() - foot.getX()) <= TRUNK_REACH
                && Math.abs(wood.getZ() - foot.getZ()) <= TRUNK_REACH;
    }

    private static Predicate<BlockState> woodOf(BlockState foot) {
        for (TagKey<Block> species : SPECIES) {
            if (foot.is(species)) {
                return state -> state.is(species);
            }
        }
        // A modded or unfamiliar tree: its own block only.
        Block block = foot.getBlock();
        return state -> state.is(block);
    }
}
