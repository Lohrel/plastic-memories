package dev.lohrel.plasticmemories.server;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Brings a whole tree down at once (ADR 021), top first, on the asking player's authority: every block
 * is checked first (BreakPermission), and if any is off limits nothing is cut, so no part of a tree is
 * left hanging over a claim's edge. The wood goes into her bag; what does not fit falls at the foot.
 * The crown falls a moment later (FallingLeaves).
 */
final class TreeFelling {
    /**
     * @param cut     what went into her bag, stack by stack, so she can hold it for the player who asked
     * @param logs    how many blocks of wood came down, each a point of wear on her axe
     * @param refused whether some block was off limits
     */
    record Felled(List<ItemStack> cut, int logs, boolean refused) {
    }

    private TreeFelling() {
    }

    static Felled fell(ServerLevel level, ServerPlayer player, TreeShape.Tree tree, Container bag) {
        List<BlockPos> standing = tree.logs().stream().filter(log -> tree.wood().test(level.getBlockState(log))).toList();
        for (BlockPos log : standing) {
            if (!BreakPermission.allowed(level, player, log, level.getBlockState(log))) {
                return new Felled(List.of(), 0, true);
            }
        }
        List<ItemStack> cut = new ArrayList<>();
        int logs = 0;
        for (BlockPos log : standing) {
            BlockState state = level.getBlockState(log);
            List<ItemStack> drops = Block.getDrops(state, level, log, level.getBlockEntity(log));
            if (!level.removeBlock(log, false)) {
                // Nothing credited for a block still standing.
                continue;
            }
            level.levelEvent(2001, log, Block.getId(state));
            logs++;
            for (ItemStack drop : drops) {
                int inserted = FoodTransfer.insertInto(bag, drop);
                if (inserted > 0) {
                    cut.add(drop.copyWithCount(inserted));
                }
                if (inserted < drop.getCount()) {
                    Block.popResource(level, tree.foot(), drop.copyWithCount(drop.getCount() - inserted));
                }
            }
        }
        FallingLeaves.after(level, player, standing);
        return new Felled(cut, logs, false);
    }
}
