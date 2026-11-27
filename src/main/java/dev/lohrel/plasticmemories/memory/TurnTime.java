package dev.lohrel.plasticmemories.memory;

/**
 * When a turn was said (ADR 029): the world's clock (its day and hour, for the stamp), the world's tick count
 * (which only ever counts up, for time away), and the real time, which goes on while a game is closed.
 *
 * @param dayTime    the world's day time in ticks: day {@code dayTime / 24000}; may stand still or be set back
 * @param ticks      the world's game time in ticks: never set back, still when the game is closed
 * @param realMillis milliseconds since the epoch
 */
public record TurnTime(long dayTime, long ticks, long realMillis) {
    public TurnTime {
        if (dayTime < 0 || ticks < 0 || realMillis < 0) {
            throw new IllegalArgumentException("A turn's time is never negative.");
        }
    }
}
