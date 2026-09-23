package dev.lohrel.plasticmemories.server;

/** One inventory slot, and whether what is in it is what the task is looking for. */
public record FoodCandidate(int slot, int count, boolean matches) {
    public FoodCandidate {
        if (slot < 0 || count < 0) {
            throw new IllegalArgumentException("Invalid inventory candidate");
        }
    }
}
