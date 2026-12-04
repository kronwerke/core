package de.kronwerke.core.village.logic;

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
            "not", "any", "all");
}
