package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.entity.PlasticNpc;
import dev.lohrel.plasticmemories.inventory.NpcInventoryMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;

/**
 * Who may open her inventory (ADR 021, 027): her editors (operators, the host, whoever placed her; ADR
 * 017) and her home's people. Asked when the screen opens and again every tick it stays open.
 */
public final class NpcInventoryAccess {
    private NpcInventoryAccess() {
    }

    public static boolean may(ServerPlayer player, PlasticNpc npc) {
        return NpcAppearanceServerPayloadHandler.canDress(player, npc)
                || HomeContainers.belongs(player.serverLevel(), npc, player);
    }

    /** Opens her inventory for this player, or tells them she does not let them. */
    public static void open(ServerPlayer player, PlasticNpc npc) {
        if (!may(player, npc)) {
            player.displayClientMessage(Component.literal("[Plastic Memories] "
                    + npc.getName().getString() + " does not let you into her things."), true);
            return;
        }
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, viewer) -> new NpcInventoryMenu(id, inventory, npc,
                        who -> who instanceof ServerPlayer server && may(server, npc)),
                npc.getName()), extra -> extra.writeVarInt(npc.getId()));
    }
}
