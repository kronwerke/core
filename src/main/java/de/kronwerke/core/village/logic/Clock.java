package de.kronwerke.core.village.logic;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The village's calendar (village.json, "calendar"): in which time zone its days are counted
 * and at which hour a day begins. A day that begins at four in the morning keeps a late
 * evening on the day it began, so a daily task taken at one at night is still yesterday's.
 * Weeks begin on Monday. Nothing here touches the game, so it is tested without one.
 */
public record Clock(ZoneId zone, int dayStarts) {
    public static final Clock DEFAULT = new Clock(ZoneId.of("Europe/Berlin"), 4);

    /** Reads village.json's "calendar"; what is missing or does not read is the default. */
    public static Clock parse(JsonElement e) {
        if (!(e instanceof JsonObject o)) return DEFAULT;
        ZoneId zone = DEFAULT.zone();
        int starts = DEFAULT.dayStarts();
        if (o.has("zone")) zone = ZoneId.of(o.get("zone").getAsString());
        if (o.has("day_starts")) starts = Math.max(0, Math.min(23, o.get("day_starts").getAsInt()));
        return new Clock(zone, starts);
    }

    /** The village's day a moment (seconds since 1970) belongs to. */
    public LocalDate day(long seconds) {
        return Instant.ofEpochSecond(seconds).atZone(zone).minusHours(dayStarts).toLocalDate();
    }

    public DayOfWeek weekday(long seconds) {
        return day(seconds).getDayOfWeek();
    }

    /** The first moment (seconds since 1970) of the village's day after the one the moment belongs to. */
    public long nextDay(long seconds) {
        return start(day(seconds).plusDays(1));
    }

    /** The first moment of the village's next week (Monday) after the moment. */
    public long nextWeek(long seconds) {
        return start(day(seconds).with(TemporalAdjusters.next(DayOfWeek.MONDAY)));
    }

    private long start(LocalDate day) {
        ZonedDateTime at = day.atStartOfDay(zone).plusHours(dayStarts);
        return at.toEpochSecond();
    }

    /**
     * When a quest that repeats can be taken again after it was finished at that moment:
     * "daily" with the next day, "weekly" with the next Monday, a number of seconds after so
     * many seconds. -1 for a quest that does not repeat.
     */
    public long again(String repeat, long finished) {
        if (repeat == null || repeat.isEmpty()) return -1;
        return switch (repeat) {
            case "daily" -> nextDay(finished);
            case "weekly" -> nextWeek(finished);
            default -> finished + Long.parseLong(repeat);
        };
    }
}
