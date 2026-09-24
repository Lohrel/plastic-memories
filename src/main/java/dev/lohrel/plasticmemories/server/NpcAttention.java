package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.npc.NpcHandle;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * An NPC looking at the player it is talking to, or at something the player pointed out. A look
 * target lasts one tick before the NPC's own behaviour takes over, so it is re-applied every tick
 * for a few seconds.
 *
 * <p>Kept apart from {@link ServerSkillTasks} on purpose: looking at someone is not work, so an NPC
 * can do it while cooking or following without losing its task.
 */
final class NpcAttention {
    /** Three seconds: long enough to read as "they turned to you", short enough not to trap them. */
    static final int DURATION_TICKS = 60;

    private static final Map<UUID, Attention> LOOKING = new HashMap<>();

    /** @param sight what the player pointed at, or null to look at the player themselves */
    private record Attention(NpcHandle npc, ServerPlayer player, PlayerSight sight, long until) {
    }

    private NpcAttention() {
    }

    static void attend(NpcHandle npc, ServerPlayer player, long gameTime) {
        LOOKING.put(npc.id(), new Attention(npc, player, null, gameTime + DURATION_TICKS));
    }

    static void attend(NpcHandle npc, ServerPlayer player, PlayerSight sight, long gameTime) {
        LOOKING.put(npc.id(), new Attention(npc, player, sight, gameTime + DURATION_TICKS));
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
            if (attention.sight() == null) {
                attention.npc().entity().getLookControl().setLookAt(attention.player(), 30, 30);
            } else {
                Vec3 there = attention.sight().position();
                attention.npc().entity().getLookControl().setLookAt(there.x, there.y, there.z);
            }
        }
    }

    static void forgetPlayer(UUID playerId) {
        LOOKING.entrySet().removeIf(entry -> entry.getValue().player().getUUID().equals(playerId));
    }

    static void clear() {
        LOOKING.clear();
    }
}
