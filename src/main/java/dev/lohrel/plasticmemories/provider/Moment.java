package dev.lohrel.plasticmemories.provider;

import dev.lohrel.plasticmemories.memory.TurnTime;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * The moment of the player's new line (ADR 029): the world's day and hour, the weather and what she is doing,
 * written as one short bracketed marker, and time away when real time passed while the world stood still.
 *
 * @param dayTime    the world's day time in ticks, for the stamp
 * @param ticks      the world's game time in ticks, for time away
 * @param weather    one word or two: Clear, Rain, Snow, Thunderstorm
 * @param doing      her running task in words, if any
 * @param realMillis milliseconds since the epoch
 */
public record Moment(long dayTime, long ticks, String weather, Optional<String> doing, long realMillis) {
    /** Her activity as told to anyone but the player she works for: busy, and nothing of what or for whom. */
    public static final String OTHERS = "OTHERS";
    private static final long TICKS_PER_DAY = 24_000;
    private static final long MILLIS_PER_TICK = 50;
    private static final long MINUTE = 60_000;
    private static final Map<String, String> DOING = Map.ofEntries(
            Map.entry("FOLLOW", "following you"), Map.entry("WAIT", "waiting where you asked"),
            Map.entry("CHOP", "chopping wood"), Map.entry("FISH", "fishing"), Map.entry("COOK", "cooking"),
            Map.entry("GIVE_FOOD", "bringing you food"), Map.entry("FETCH_ITEM", "fetching something for you"),
            Map.entry("SIT", "sitting"), Map.entry("BATH", "bathing"), Map.entry("WATCH_SKY", "watching the sky"),
            Map.entry("SHOW_ME", "leading the way"), Map.entry("EAT", "eating"), Map.entry("SHARE_MEAL", "eating with you"),
            Map.entry("PET_ANIMAL", "petting an animal"), Map.entry("DANCE", "dancing"),
            Map.entry("FACE_PLAYER", "turned to you"), Map.entry("LOOK_THERE", "looking where you pointed"),
            Map.entry("OTHERS", "busy with someone else's request"));

    public Moment {
        Objects.requireNonNull(weather, "weather");
        Objects.requireNonNull(doing, "doing");
    }

    /** "Day 12, 08:15": the world's day 1 starts at 06:00, a thousand ticks an hour. */
    public static String stamp(long gameTime) {
        long day = gameTime / TICKS_PER_DAY + 1;
        long ofDay = gameTime % TICKS_PER_DAY;
        return String.format("Day %d, %02d:%02d", day, (ofDay / 1000 + 6) % 24, ofDay % 1000 * 60 / 1000);
    }

    /**
     * The new line's marker. With the last remembered turn's time, also how long the player was away, when
     * much more real time passed than the world's clock shows (the game was closed).
     */
    public String marker(Optional<TurnTime> last) {
        StringBuilder marker = new StringBuilder("[").append(stamp(dayTime)).append(' ').append(partOfDay(dayTime))
                .append(" · ").append(weather);
        doing.ifPresent(task -> marker.append(" · She is: ").append(task));
        last.flatMap(this::away).ifPresent(away -> marker.append(" · You were away ").append(away));
        return marker.append(']').toString();
    }

    /** Her running task in words; one not worded yet reads as itself. */
    public static String doing(String activity) {
        return DOING.getOrDefault(activity, activity.toLowerCase(java.util.Locale.ROOT).replace('_', ' '));
    }

    private static String partOfDay(long gameTime) {
        long hour = (gameTime % TICKS_PER_DAY / 1000 + 6) % 24;
        if (hour < 5 || hour >= 21) {
            return "night";
        }
        if (hour < 7) {
            return "dawn";
        }
        if (hour < 12) {
            return "morning";
        }
        if (hour < 14) {
            return "midday";
        }
        return hour < 18 ? "afternoon" : "evening";
    }

    /**
     * Half an hour or more of real time in which the world moved less than half as much: the game was
     * closed. Its tick count, not its clock, which a world may stop or set back; half, as a slow server
     * runs its ticks late without anyone leaving.
     */
    private Optional<String> away(TurnTime last) {
        long gap = realMillis - last.realMillis();
        long played = Math.max(0, ticks - last.ticks()) * MILLIS_PER_TICK;
        long idle = gap - played;
        if (gap < 30 * MINUTE || played * 2 >= gap) {
            return Optional.empty();
        }
        return Optional.of(idle < 6 * 60 * MINUTE ? "for a while" : idle < 48 * 60 * MINUTE ? "for many hours" : "for days");
    }
}
