package dev.lohrel.plasticmemories.server;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Whether the asking player could open a block themselves, as claim and protection mods see it: a
 * right-click event in their name, which those mods cancel or deny for someone else's claim (ADR 021:
 * a home never overrides a land-claim mod). The vanilla rules (spawn protection, locks) are
 * VanillaContainerAccess's.
 *
 * <p>Handlers of this event may act as well as refuse (pick the block up, place the held item, tell
 * the player they may not). So it is posted for the off hand, which claim mods check and most others
 * leave alone, and asked once per player and block for a few seconds, not at every step of a task.
 * Untested with such mods: to be seen in play.
 */
final class OpenPermission {
    private static final long REMEMBERED_TICKS = 100;
    private static final int REMEMBERED_MAX = 256;
    /** (player, block) to (game time asked, answer), oldest first. Server thread only. */
    private static final Map<Key, Answer> ANSWERS = new LinkedHashMap<>(16, 0.75f, false) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Answer> eldest) {
            return size() > REMEMBERED_MAX;
        }
    };

    private record Key(UUID player, long block) {
    }

    private record Answer(long askedAt, boolean allowed) {
    }

    private OpenPermission() {
    }

    static boolean allowed(ServerPlayer player, BlockPos pos) {
        long now = player.serverLevel().getGameTime();
        Key key = new Key(player.getUUID(), pos.asLong());
        Answer known = ANSWERS.get(key);
        if (known != null && now - known.askedAt() >= 0 && now - known.askedAt() < REMEMBERED_TICKS) {
            return known.allowed();
        }
        PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.OFF_HAND,
                pos, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        NeoForge.EVENT_BUS.post(event);
        boolean allowed = !event.isCanceled() && event.getUseBlock() != TriState.FALSE;
        ANSWERS.put(key, new Answer(now, allowed));
        return allowed;
    }
}
