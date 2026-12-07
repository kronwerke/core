package de.kronwerke.core.village.logic;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * What the server keeps for one player of the village: quests with their progress, unlocks,
 * flags, counters, points, lasting effects, the chunks seen and which quest is followed. It
 * is one JSON file per player (village/States) and travels with the player from server to
 * server as that same JSON.
 */
public final class PlayerState {
    public static final String ACTIVE = "active", DONE = "done";

    /** One quest of a player: running or finished, and how far each task is. */
    public static final class Quest {
        public String state = ACTIVE;
        public final Map<String, Long> tasks = new LinkedHashMap<>();
        /** Seconds since 1970. */
        public long started, finished;
        /** How often it was finished; a quest that repeats is taken anew and keeps the count. */
        public int runs;
    }

    /** The number of the season this state belongs to; -1 while no season was known when it was made. */
    public int season = -1;
    public final Set<String> known = new LinkedHashSet<>();
    public final Map<String, Quest> quests = new LinkedHashMap<>();
    public final Set<String> unlocks = new LinkedHashSet<>();
    public final Set<String> flags = new LinkedHashSet<>();
    public final Map<String, Long> counters = new LinkedHashMap<>();
    public final Map<String, Long> points = new LinkedHashMap<>();
    /** Lasting effects: the effect's id and its level (1 is the first). */
    public final Map<String, Integer> effects = new LinkedHashMap<>();
    /** Lasting changes of attributes: the attribute's id and what is added. */
    public final Map<String, Double> attributes = new LinkedHashMap<>();
    /** Chunks seen, by world (a dimension's id, or role/dimension on a side world that is no dimension server). */
    public final Map<String, Seen> seen = new LinkedHashMap<>();
    public String followed = "";

    /** Finished at least once: a quest that repeats stays done while it runs again. */
    public boolean done(String quest) {
        Quest q = quests.get(quest);
        return q != null && (DONE.equals(q.state) || q.runs > 0);
    }

    public boolean active(String quest) {
        Quest q = quests.get(quest);
        return q != null && ACTIVE.equals(q.state);
    }

    public long counter(String name) {
        return counters.getOrDefault(name, 0L);
    }

    public long points(String name) {
        return points.getOrDefault(name, 0L);
    }

    public int seen(String world) {
        Seen s = seen.get(world);
        return s == null ? 0 : s.count();
    }

    /** Nothing kept at all: such a state needs no file. */
    public boolean empty() {
        return known.isEmpty() && quests.isEmpty() && unlocks.isEmpty() && flags.isEmpty() && counters.isEmpty() && points.isEmpty() && effects.isEmpty()
                && attributes.isEmpty() && seen.isEmpty();
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("season", season);
        o.add("known", list(known));
        JsonObject qs = new JsonObject();
        for (Map.Entry<String, Quest> e : quests.entrySet()) {
            JsonObject q = new JsonObject();
            q.addProperty("state", e.getValue().state);
            JsonObject t = new JsonObject();
            e.getValue().tasks.forEach(t::addProperty);
            q.add("tasks", t);
            q.addProperty("started", e.getValue().started);
            if (e.getValue().finished != 0) q.addProperty("finished", e.getValue().finished);
            if (e.getValue().runs != 0) q.addProperty("runs", e.getValue().runs);
            qs.add(e.getKey(), q);
        }
        o.add("quests", qs);
        o.add("unlocks", list(unlocks));
        o.add("flags", list(flags));
        o.add("counters", numbers(counters));
        o.add("points", numbers(points));
        o.add("effects", numbers(effects));
        o.add("attributes", numbers(attributes));
        JsonObject s = new JsonObject();
        seen.forEach((world, chunks) -> s.add(world, chunks.toJson()));
        o.add("seen", s);
        o.addProperty("followed", followed);
        return o;
    }

    /** Reads a state. Parts that do not read are left empty; a state is never refused as a whole. */
    public static PlayerState fromJson(JsonObject o) {
        PlayerState s = new PlayerState();
        if (o == null) return s;
        s.season = o.has("season") ? num(o.get("season")).intValue() : -1;
        strings(o.get("known"), s.known);
        if (o.get("quests") instanceof JsonObject qs) {
            for (Map.Entry<String, JsonElement> e : qs.entrySet()) {
                if (!(e.getValue() instanceof JsonObject q)) continue;
                Quest quest = new Quest();
                quest.state = DONE.equals(str(q.get("state"))) ? DONE : ACTIVE;
                if (q.get("tasks") instanceof JsonObject t) for (Map.Entry<String, JsonElement> te : t.entrySet()) quest.tasks.put(te.getKey(), num(te.getValue()).longValue());
                quest.started = num(q.get("started")).longValue();
                quest.finished = num(q.get("finished")).longValue();
                quest.runs = num(q.get("runs")).intValue();
                s.quests.put(e.getKey(), quest);
            }
        }
        strings(o.get("unlocks"), s.unlocks);
        strings(o.get("flags"), s.flags);
        if (o.get("counters") instanceof JsonObject c) for (Map.Entry<String, JsonElement> e : c.entrySet()) s.counters.put(e.getKey(), num(e.getValue()).longValue());
        if (o.get("points") instanceof JsonObject c) for (Map.Entry<String, JsonElement> e : c.entrySet()) s.points.put(e.getKey(), num(e.getValue()).longValue());
        if (o.get("effects") instanceof JsonObject c) for (Map.Entry<String, JsonElement> e : c.entrySet()) s.effects.put(e.getKey(), num(e.getValue()).intValue());
        if (o.get("attributes") instanceof JsonObject c) for (Map.Entry<String, JsonElement> e : c.entrySet()) s.attributes.put(e.getKey(), num(e.getValue()).doubleValue());
        if (o.get("seen") instanceof JsonObject w) {
            for (Map.Entry<String, JsonElement> e : w.entrySet()) if (e.getValue() instanceof JsonObject chunks) s.seen.put(e.getKey(), Seen.fromJson(chunks));
        }
        s.followed = str(o.get("followed"));
        return s;
    }

    private static JsonArray list(Set<String> set) {
        JsonArray a = new JsonArray();
        set.forEach(a::add);
        return a;
    }

    private static JsonObject numbers(Map<String, ? extends Number> map) {
        JsonObject o = new JsonObject();
        map.forEach(o::addProperty);
        return o;
    }

    private static void strings(JsonElement e, Set<String> into) {
        if (e instanceof JsonArray a) for (JsonElement x : a) if (x.isJsonPrimitive()) into.add(x.getAsString());
    }

    private static Number num(JsonElement e) {
        try {
            return e != null && e.isJsonPrimitive() ? e.getAsNumber().doubleValue() : 0;
        } catch (RuntimeException ex) {
            return 0;
        }
    }

    private static String str(JsonElement e) {
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }
}
