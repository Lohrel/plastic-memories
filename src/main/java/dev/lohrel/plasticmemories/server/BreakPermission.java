package dev.lohrel.plasticmemories.server;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * Whether the NPC may break a block for the asking player: only what they could break themselves. The
 * world's own rule (spawn protection), the game's (adventure mode, game-master blocks), then a break
 * event in their name, which protection and claim mods may cancel: NeoForge's own checks, without the
 * player's held item, which has nothing to do with her work.
 */
final class BreakPermission {
    private BreakPermission() {
    }

    static boolean allowed(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state) {
        if (!level.mayInteract(player, pos)
                || player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer())
                || (state.getBlock() instanceof GameMasterBlock && !player.canUseGameMasterBlocks())) {
            return false;
        }
        BlockEvent.BreakEvent event = FallingTreeCompat.breakEvent(level, pos, state, player)
                .orElseGet(() -> new BlockEvent.BreakEvent(level, pos, state, player));
        return !NeoForge.EVENT_BUS.post(event).isCanceled();
    }
}
