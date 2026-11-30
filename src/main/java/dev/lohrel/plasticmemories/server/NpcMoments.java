package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.network.NpcMomentPayload;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Moments she speaks up about (ADR 036 §2), told to her owner only, for now: who else hears her is left
 * for later. Whether she says it now or next time is the owner's client's call (earshot, a minute apart).
 */
public final class NpcMoments {
    /** The last moment each NPC had, told or not, for the game tests. */
    private static final Map<UUID, NpcMomentPayload> LAST = new ConcurrentHashMap<>();

    private NpcMoments() {
    }

    /** She ate this, starving, though it is raw or spoiled (ADR 036 §1.6). */
    public static void ateRawStarving(PlasticNpc npc, ItemStack food) {
        tell(npc, new NpcMomentPayload(npc.getUUID(), NpcMomentPayload.Kind.ATE_RAW_STARVING,
                BuiltInRegistries.ITEM.getKey(food.getItem())));
    }

    private static void tell(PlasticNpc npc, NpcMomentPayload moment) {
        LAST.put(npc.getUUID(), moment);
        ownerToTell(npc).ifPresent(owner -> PacketDistributor.sendToPlayer(owner, moment));
    }

    /** Her owner, when online in her world. */
    static Optional<ServerPlayer> ownerToTell(PlasticNpc npc) {
        if (!(npc.level() instanceof ServerLevel level)) {
            return Optional.empty();
        }
        return npc.owner().map(id -> level.getServer().getPlayerList().getPlayer(id))
                .filter(player -> player.level() == level);
    }

    static Optional<NpcMomentPayload> last(UUID npc) {
        return Optional.ofNullable(LAST.get(npc));
    }
}
