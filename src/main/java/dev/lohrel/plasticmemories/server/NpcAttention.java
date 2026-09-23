package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.npc.NpcHandle;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

/**
 * An NPC looking at the player it is talking to. A look target lasts one tick before the NPC's own
 * behaviour takes over, so it is re-applied every tick for a few seconds.
 *
 * <p>Kept apart from {@link ServerSkillTasks} on purpose: looking at someone is not work, so an NPC
 * can do it while cooking or following without losing its task.
 */
final class NpcAttention {
    /** Three seconds: long enough to read as "they turned to you", short enough not to trap them. */
    static final int DURATION_TICKS = 60;

    private static final Map<UUID, Attention> LOOKING = new HashMap<>();

    private record Attention(NpcHandle npc, ServerPlayer player, long until) {
    }

    private NpcAttention() {
    }

    static void attend(NpcHandle npc, ServerPlayer player, long gameTime) {
        LOOKING.put(npc.id(), new Attention(npc, player, gameTime + DURATION_TICKS));
    }

    static void tick(long gameTime) {
        Iterator<Map.Entry<UUID, Attention>> iterator = LOOKING.entrySet().iterator();
        while (iterator.hasNext()) {
            Attention attention = iterator.next().getValue();
            if (gameTime >= attention.until()
                    || attention.npc().entity().isRemoved()
                    || !attention.player().isAlive()
                    || attention.player().hasDisconnected()) {
                iterator.remove();
                continue;
            }
            attention.npc().entity().getLookControl().setLookAt(attention.player(), 30, 30);
        }
    }

    static void forgetPlayer(UUID playerId) {
        LOOKING.entrySet().removeIf(entry -> entry.getValue().player().getUUID().equals(playerId));
    }

    static void clear() {
        LOOKING.clear();
    }
}
