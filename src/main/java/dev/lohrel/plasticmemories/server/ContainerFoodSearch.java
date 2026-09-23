package dev.lohrel.plasticmemories.server;

import dev.lohrel.plasticmemories.npc.NpcHandle;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Answers "could COOK find food in a nearby container right now?" without moving anything. */
public final class ContainerFoodSearch {
    private ContainerFoodSearch() {
    }

    public static boolean hasNearbyFood(ServerLevel level, NpcHandle npc, ServerPlayer player) {
        return NearbyContainerLocator.find(level, npc.entity()).stream()
                .map(position -> VanillaContainerAccess.resolveAccessible(level, position, player))
                .flatMap(java.util.Optional::stream)
                .map(container -> FoodTransfer.planFoodMove(
                        container, npc.inventory(), npc.inventory().getContainerSize(), GiveFoodTask.MAX_DELIVERY_QUANTITY))
                .anyMatch(plan -> plan.result() == FoodTransferPlan.Result.READY);
    }
}
