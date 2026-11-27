package dev.lohrel.plasticmemories.home;

import dev.lohrel.plasticmemories.PlasticMemories;
import dev.lohrel.plasticmemories.entity.NpcEntities;
import dev.lohrel.plasticmemories.network.HomeOutlinesPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Sends a player holding the Home Deed the homes they may see, once a second, so the client can draw them. */
@EventBusSubscriber(modid = PlasticMemories.MOD_ID)
public final class HomeOutlineSender {
    /** Once a second: fresh enough after a click, and nothing at all once the deed is put away. */
    static final int EVERY_TICKS = 20;

    private HomeOutlineSender() {
    }

    @SubscribeEvent
    static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % EVERY_TICKS != 0
                || !(player.getMainHandItem().is(NpcEntities.HOME_DEED.get())
                || player.getOffhandItem().is(NpcEntities.HOME_DEED.get()))) {
            return;
        }
        String dimension = player.serverLevel().dimension().location().toString();
        PacketDistributor.sendToPlayer(player, new HomeOutlinesPayload(dimension, HomeOutlines.visibleTo(
                HomesSavedData.get(player.serverLevel()).all(), player.getUUID(), HomeDeedItem.operator(player),
                dimension, player.blockPosition())));
    }
}
