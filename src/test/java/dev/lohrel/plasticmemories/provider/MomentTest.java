package dev.lohrel.plasticmemories.provider;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.lohrel.plasticmemories.memory.TurnTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** ADR 029: the moment of a line, in a few tokens. */
final class MomentTest {
    private static final long MINUTE = 60_000;
    private static final long HOUR = 60 * MINUTE;
    // Day 12 at 08:15: the world's day starts at 06:00, 1000 ticks an hour.
    private static final long DAY_12_0815 = 11 * 24_000L + 2_250;
    private static final long TICKS_PER_MINUTE = 1_200;

    private static Moment now(long ticks, long realMillis) {
        return new Moment(DAY_12_0815, ticks, "Clear", Optional.empty(), realMillis);
    }

    @Test
    void gameTimeIsADayAndAnHour() {
        assertEquals("Day 1, 06:00", Moment.stamp(0));
        assertEquals("Day 12, 08:15", Moment.stamp(DAY_12_0815));
        assertEquals("Day 1, 00:30", Moment.stamp(18_500));
    }

    @Test
    void theNewLinesMarkerSaysTheTimeTheWeatherAndWhatSheIsDoing() {
        assertEquals("[Day 12, 08:15 morning · Rain · She is: following you]",
                new Moment(DAY_12_0815, 0, "Rain", Optional.of("following you"), HOUR).marker(Optional.empty()));
        assertEquals("[Day 12, 08:15 morning · Rain]",
                new Moment(DAY_12_0815, 0, "Rain", Optional.empty(), HOUR).marker(Optional.empty()));
    }

    /** The world's ticks stop when a single-player game is closed: real time without them is time away. */
    @Test
    void timeAwayIsSaidWhenTheWorldDidNotMoveWithIt() {
        long ticks = 1_000_000;
        Moment moment = now(ticks, 100 * HOUR);
        assertEquals("[Day 12, 08:15 morning · Clear · You were away for a while]",
                moment.marker(Optional.of(new TurnTime(DAY_12_0815, ticks - 100, 98 * HOUR))));
        assertEquals("[Day 12, 08:15 morning · Clear · You were away for many hours]",
                moment.marker(Optional.of(new TurnTime(DAY_12_0815, ticks - 100, 88 * HOUR))));
        assertEquals("[Day 12, 08:15 morning · Clear · You were away for days]",
                moment.marker(Optional.of(new TurnTime(DAY_12_0815, ticks - 100, 20 * HOUR))));
    }

    /** Review, 2026-11-27: a stopped daylight cycle, a clock set back, or a slow server is not time away. */
    @Test
    void playingOnIsNotTimeAwayWhateverTheClockDoes() {
        long ticks = 1_000_000;
        long anHourOfPlay = 60 * TICKS_PER_MINUTE;
        // doDaylightCycle off: the day time never moved, the ticks did.
        assertEquals("[Day 12, 08:15 morning · Clear]",
                now(ticks, 100 * HOUR).marker(Optional.of(new TurnTime(DAY_12_0815, ticks - anHourOfPlay, 99 * HOUR))));
        // /time set day: the clock went back to day 1; the ticks went on.
        assertEquals("[Day 12, 08:15 morning · Clear]",
                now(ticks, 100 * HOUR).marker(Optional.of(new TurnTime(40 * 24_000L, ticks - anHourOfPlay, 99 * HOUR))));
        // A server running its ticks at 60% of real time for an hour.
        assertEquals("[Day 12, 08:15 morning · Clear]",
                now(ticks, 100 * HOUR).marker(Optional.of(new TurnTime(DAY_12_0815, ticks - anHourOfPlay * 6 / 10, 99 * HOUR))));
        // Under half an hour between lines is never time away.
        assertEquals("[Day 12, 08:15 morning · Clear]",
                now(ticks, 100 * HOUR).marker(Optional.of(new TurnTime(DAY_12_0815, ticks, 100 * HOUR - 29 * MINUTE))));
    }

    @Test
    void herRunningTaskIsSaidInWords() {
        assertEquals("following you", Moment.doing("FOLLOW"));
        assertEquals("chopping wood", Moment.doing("CHOP"));
        assertEquals("fetching something for you", Moment.doing("FETCH_ITEM"));
        assertEquals("busy with someone else's request", Moment.doing(Moment.OTHERS));
        assertEquals("prospect", Moment.doing("PROSPECT"), "one not worded yet reads as itself");
    }
}
