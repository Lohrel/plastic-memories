package dev.lohrel.plasticmemories.server;

import java.util.OptionalInt;

public record FoodTransferPlan(Result result, OptionalInt sourceSlot, int quantity) {
    public static FoodTransferPlan ready(int sourceSlot, int quantity) {
        return new FoodTransferPlan(Result.READY, OptionalInt.of(sourceSlot), quantity);
    }

    public static FoodTransferPlan failed(Result result) {
        return new FoodTransferPlan(result, OptionalInt.empty(), 0);
    }

    public enum Result {
        READY,
        NO_FOOD,
        INVENTORY_FULL
    }
}
