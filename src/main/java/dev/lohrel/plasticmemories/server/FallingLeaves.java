package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.PlasticMemories;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * A felled tree's crown comes down with it rather than floating (ADR 021). The leaves it leaves
 * without a log in reach are the ones the game would let decay, slowly and at random; these fall a
 * moment after the trunk, once the game has worked out which they are. Leaves someone placed never
 * decay, and a neighbour's crown keeps its own trunk: both stay.
 */
@EventBusSubscriber(modid = PlasticMemories.MOD_ID)
final class FallingLeaves {
    /** The game spreads "how far to a log" one leaf per tick: by then the crown knows it is cut off. */
    private static final int SETTLE_TICKS = 20;
    /** As far from a log as leaves live, in the game's own rule. */
    private static final int REACH = LeavesBlock.DECAY_DISTANCE;
    /** A jungle giant's crown, with room to spare; a bound on the work one felling can queue. */
    private static final int MAX_LEAVES = 2048;

    private record Crown(ServerLevel level, ServerPlayer player, List<BlockPos> leaves, long due) {
    }

    private static final List<Crown> WAITING = new ArrayList<>();

    private FallingLeaves() {
    }

    /** The leaves around where these logs stood; checked again, and brought down, a moment later. */
    static void after(ServerLevel level, ServerPlayer player, List<BlockPos> felled) {
        List<BlockPos> leaves = crownOf(level, felled);
        if (!leaves.isEmpty()) {
            WAITING.add(new Crown(level, player, leaves, level.getGameTime() + SETTLE_TICKS));
        }
    }

    /** Natural leaves within reach of the felled logs, through leaves only. */
    private static List<BlockPos> crownOf(ServerLevel level, List<BlockPos> felled) {
        Set<BlockPos> seen = new HashSet<>(felled);
        Queue<BlockPos> frontier = new ArrayDeque<>(felled);
        List<BlockPos> leaves = new ArrayList<>();
        for (int step = 0; step < REACH && !frontier.isEmpty() && leaves.size() < MAX_LEAVES; step++) {
            Queue<BlockPos> next = new ArrayDeque<>();
            for (BlockPos from : frontier) {
                for (Direction direction : Direction.values()) {
                    BlockPos position = from.relative(direction);
                    // Loaded first: reading a block of an unloaded chunk would load it from disk.
                    if (seen.add(position) && level.isLoaded(position) && natural(level.getBlockState(position))
                            && leaves.size() < MAX_LEAVES) {
                        leaves.add(position);
                        next.add(position);
                    }
                }
            }
            frontier = next;
        }
        return leaves;
    }

    private static boolean natural(BlockState state) {
        return state.is(BlockTags.LEAVES) && state.hasProperty(LeavesBlock.PERSISTENT)
                && !state.getValue(LeavesBlock.PERSISTENT);
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        // Taken off the list before any falls: a break could, through other mods, fell another tree.
        List<Crown> due = new ArrayList<>();
        Iterator<Crown> crowns = WAITING.iterator();
        while (crowns.hasNext()) {
            Crown crown = crowns.next();
            if (crown.level().getGameTime() >= crown.due()) {
                crowns.remove();
                due.add(crown);
            }
        }
        due.forEach(FallingLeaves::fall);
    }

    /** Only what is still a natural leaf with no log in reach, and what the player may break. */
    private static void fall(Crown crown) {
        ServerLevel level = crown.level();
        for (BlockPos position : crown.leaves()) {
            if (!level.isLoaded(position)) {
                // Gone out of reach meanwhile: left to decay as the game would, rather than loaded.
                continue;
            }
            BlockState state = level.getBlockState(position);
            if (natural(state) && state.hasProperty(LeavesBlock.DISTANCE)
                    && state.getValue(LeavesBlock.DISTANCE) >= REACH
                    && BreakPermission.allowed(level, crown.player(), position, state)) {
                // As decay does, quietly (a crown breaking with a sound per leaf is a roar): its
                // saplings and apples drop where it was.
                Block.dropResources(state, level, position);
                level.removeBlock(position, false);
            }
        }
    }

    @SubscribeEvent
    static void clear(ServerStoppingEvent event) {
        WAITING.clear();
    }
}
