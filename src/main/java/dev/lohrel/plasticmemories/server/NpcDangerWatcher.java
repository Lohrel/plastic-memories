package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.network.NpcDangerPayload;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Tells nearby players when something has started hunting an NPC, so their client can have the NPC
 * say something about it.
 *
 * <p>Driven by the moment a mob picks its target rather than by looking around every tick: that is
 * the one instant where the game itself knows a villager is being hunted, and by what.
 */
@EventBusSubscriber(modid = PlasticMemories.MOD_ID)
public final class NpcDangerWatcher {
    /** How far a player can be and still be told. Beyond this they cannot see it happening. */
    private static final double NOTIFY_RANGE = 24.0;
    /** One warning per NPC per half a minute: a raid must not turn into a queue of chat lines. */
    private static final int QUIET_TICKS = 20 * 30;

    private static final Map<UUID, Long> LAST_WARNED = new HashMap<>();

    private NpcDangerWatcher() {
    }

    @SubscribeEvent
    static void hostileTookAim(LivingChangeTargetEvent event) {
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (!(event.getEntity() instanceof Enemy)
                || target == null
                || !(target.level() instanceof ServerLevel level)
                || !ServerNpcs.isSupported(target)) {
            return;
        }
        long gameTime = level.getGameTime();
        Long lastWarned = LAST_WARNED.get(target.getUUID());
        if (lastWarned != null && gameTime - lastWarned < QUIET_TICKS) {
            return;
        }
        LAST_WARNED.put(target.getUUID(), gameTime);

        var attacker = BuiltInRegistries.ENTITY_TYPE.getKey(event.getEntity().getType());
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(target) <= NOTIFY_RANGE * NOTIFY_RANGE) {
                PacketDistributor.sendToPlayer(player, new NpcDangerPayload(target.getUUID(), attacker));
            }
        }
    }

    @SubscribeEvent
    static void clear(ServerStoppingEvent event) {
        LAST_WARNED.clear();
    }
}
