package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.home.HomeArea;
import dev.lohrel.plasticmemories.npc.NpcHandle;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Answers "is there food in her kitchen right now?" without moving anything (ADR 021, 025). */
public final class ContainerFoodSearch {
    private ContainerFoodSearch() {
    }

    public static boolean hasNearbyFood(ServerLevel level, NpcHandle npc, ServerPlayer player) {
        return HomeContainers.containers(level, npc.entity(), HomeArea.KITCHEN, player).stream()
                .map(position -> HomeContainers.peek(level, npc.entity(), position, player, HomeArea.KITCHEN))
                .flatMap(java.util.Optional::stream)
                .map(container -> FoodTransfer.planFoodMove(
                        container, npc.inventory(), npc.inventory().getContainerSize(), GiveFoodTask.MAX_DELIVERY_QUANTITY))
                .anyMatch(plan -> plan.result() == FoodTransferPlan.Result.READY);
    }
}
