package de.kronwerke.core.village.logic;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The conditions of the village's data (docs/VILLAGE.md): one form for which node opens a
 * conversation, whether a choice shows and what a quest needs. An object holds when every
 * key in it holds; no condition at all holds.
 */
public final class Cond {
    /** What a condition is asked against: a player's state and the season. */
    public interface Facts {
        boolean done(String quest);

        boolean active(String quest);

        /** Running and every task done. */
        boolean ready(String quest);

        /** Not taken, and what it requires holds. */
        boolean available(String quest);

        boolean unlock(String name);

        /** The season's stage, 1 to 5. */
        int stage();

        /** How many of an item (an id or a #tag) the player carries. */
        int carried(String item);

        boolean flag(String name);

        long counter(String name);

        long points(String name);

        boolean knows(String kind);

        /** The village's day today (village.json, "calendar"); the default calendar's unless the facts know the village's. */
        default LocalDate today() {
            return Clock.DEFAULT.day(System.currentTimeMillis() / 1000);
        }

        /** Whether the game has an item of that id: data can wait for content a later Core brings. Nothing exists unless the facts know the game. */
        default boolean exists(String item) {
            return false;
        }
    }

    private interface One {
        boolean holds(String name);
    }

    private Cond() {
    }

    public static boolean holds(JsonElement cond, Facts f) {
        if (cond == null || cond.isJsonNull()) return true;
        if (!cond.isJsonObject()) return false;
        for (Map.Entry<String, JsonElement> e : cond.getAsJsonObject().entrySet()) {
            if (!key(e.getKey(), e.getValue(), f)) return false;
        }
        return true;
    }

    private static boolean key(String key, JsonElement v, Facts f) {
        switch (key) {
            case "done":
                return each(v, f::done);
            case "active":
                return each(v, f::active);
            case "ready":
                return each(v, f::ready);
            case "available":
                return each(v, f::available);
            case "unlock":
                return each(v, f::unlock);
            case "flag":
                return each(v, f::flag);
            case "knows":
                return each(v, f::knows);
            case "stage":
                return v.isJsonPrimitive() && f.stage() >= v.getAsInt();
            case "has": {
                if (!v.isJsonObject()) return false;
                JsonObject o = v.getAsJsonObject();
                return o.has("item") && f.carried(o.get("item").getAsString()) >= (o.has("count") ? o.get("count").getAsInt() : 1);
            }
            case "counter": {
                if (!v.isJsonObject()) return false;
                JsonObject o = v.getAsJsonObject();
                return o.has("name") && f.counter(o.get("name").getAsString()) >= (o.has("min") ? o.get("min").getAsLong() : 1);
            }
            case "points": {
                if (!v.isJsonObject()) return false;
                JsonObject o = v.getAsJsonObject();
                return o.has("name") && f.points(o.get("name").getAsString()) >= (o.has("min") ? o.get("min").getAsLong() : 1);
            }
            case "weekday": {
                // a list of days is one of them: a quest of the weekend is there on Saturday and on Sunday
                DayOfWeek today = f.today().getDayOfWeek();
                if (v.isJsonPrimitive()) return weekday(v.getAsString()) == today;
                if (!v.isJsonArray()) return false;
                for (JsonElement d : v.getAsJsonArray()) if (d.isJsonPrimitive() && weekday(d.getAsString()) == today) return true;
                return false;
            }
            case "date":
                return date(v, f.today());
            case "exists":
                return each(v, f::exists);
            case "not":
                return !holds(v, f);
            case "any": {
                if (!v.isJsonArray()) return false;
                for (JsonElement c : v.getAsJsonArray()) if (holds(c, f)) return true;
                return false;
            }
            case "all": {
                if (!v.isJsonArray()) return false;
                for (JsonElement c : v.getAsJsonArray()) if (!holds(c, f)) return false;
                return true;
            }
            default:
                // a key this Core does not know never holds: a newer file must not open what it meant to close
                return false;
        }
    }

    /** "mon" or "monday" (any case) for a weekday, null for anything else. */
    static DayOfWeek weekday(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        for (DayOfWeek d : DayOfWeek.values()) {
            String full = d.name().toLowerCase(Locale.ROOT);
            if (n.equals(full) || n.equals(full.substring(0, 3))) return d;
        }
        return null;
    }

    /** "2027-02-14" for one day, or {"from": ..., "to": ...} with both days in it; a side left out is open. */
    private static boolean date(JsonElement v, LocalDate today) {
        try {
            if (v.isJsonPrimitive()) return today.equals(LocalDate.parse(v.getAsString()));
            if (!v.isJsonObject()) return false;
            JsonObject o = v.getAsJsonObject();
            if (o.has("from") && today.isBefore(LocalDate.parse(o.get("from").getAsString()))) return false;
            return !(o.has("to") && today.isAfter(LocalDate.parse(o.get("to").getAsString())));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** A name or a list of names: all of them. */
    private static boolean each(JsonElement v, One test) {
        if (v.isJsonPrimitive()) return test.holds(v.getAsString());
        if (!v.isJsonArray()) return false;
        JsonArray a = v.getAsJsonArray();
        for (JsonElement e : a) if (!e.isJsonPrimitive() || !test.holds(e.getAsString())) return false;
        return true;
    }

    /** The keys a condition may use, for the check of the files. */
    public static final java.util.Set<String> KEYS = java.util.Set.of("done", "active", "ready", "available", "unlock", "flag", "knows", "stage", "has", "counter", "points",
            "weekday", "date", "exists", "not", "any", "all");
}
