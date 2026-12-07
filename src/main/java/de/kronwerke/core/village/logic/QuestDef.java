package de.kronwerke.core.village.logic;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * A quest as the data describes it (docs/VILLAGE.md), and the arithmetic of its tasks: how
 * far a task is and whether it is done. Nothing here touches the game, so it is tested
 * without one.
 */
public record QuestDef(String id, String kind, JsonElement title, JsonElement text, JsonElement requires, List<Task> tasks, List<JsonObject> rewards, boolean auto, int order,
        String repeat) {
    public static final Set<String> TASKS = Set.of("give", "have", "kill", "visit", "explore", "craft", "talk", "counter", "catch");
    public static final Set<String> REWARDS = Set.of("item", "unlock", "points", "effect", "attribute", "command", "counter");

    /** One task: its name within the quest, its kind, how many it wants, and the rest of what the data says. */
    public record Task(String id, String type, long count, JsonObject def) {
        public String str(String key) {
            return def.has(key) && def.get(key).isJsonPrimitive() ? def.get(key).getAsString() : "";
        }

        /** Counted by the server as things happen and kept with the quest; the others are looked up when asked. */
        public boolean counted() {
            return type.equals("give") || type.equals("kill") || type.equals("craft") || type.equals("visit") || type.equals("talk") || type.equals("catch");
        }
    }

    /** What a task's progress is read from besides the quest's own counts. */
    public interface Live {
        int carried(String item);

        long counter(String name);

        int seen(String dimension);
    }

    /** Reads a quest; throws IllegalArgumentException with what is wrong. */
    public static QuestDef parse(String kind, String name, JsonObject o, int place) {
        String id = kind + "/" + name;
        List<Task> tasks = new ArrayList<>();
        if (o.get("tasks") instanceof JsonArray a) {
            for (int i = 0; i < a.size(); i++) {
                if (!(a.get(i) instanceof JsonObject t)) throw new IllegalArgumentException(id + ": task " + i + " is no object");
                String type = t.has("type") ? t.get("type").getAsString() : "";
                if (!TASKS.contains(type)) throw new IllegalArgumentException(id + ": task " + i + " has no known type (" + type + ")");
                String tid = t.has("id") ? t.get("id").getAsString() : "t" + i;
                for (Task before : tasks) if (before.id().equals(tid)) throw new IllegalArgumentException(id + ": two tasks are called " + tid);
                long count = t.has("count") ? Math.max(1, t.get("count").getAsLong()) : 1;
                if (type.equals("visit") || type.equals("talk")) count = 1;
                String need = switch (type) {
                    case "give", "have", "craft" -> "item";
                    case "kill", "catch" -> "entity";
                    case "explore" -> "dimension";
                    case "talk" -> "npc";
                    case "counter" -> "name";
                    default -> null;
                };
                if (need != null && !t.has(need)) throw new IllegalArgumentException(id + ": task " + tid + " (" + type + ") needs \"" + need + "\"");
                if (type.equals("visit") && !t.has("dimension") && !t.has("pos") && !t.has("biome") && !t.has("structure")) {
                    throw new IllegalArgumentException(id + ": task " + tid + " (visit) names no place");
                }
                tasks.add(new Task(tid, type, count, t));
            }
        }
        List<JsonObject> rewards = new ArrayList<>();
        if (o.get("rewards") instanceof JsonArray a) {
            for (JsonElement e : a) {
                if (!(e instanceof JsonObject r)) throw new IllegalArgumentException(id + ": a reward is no object");
                if (REWARDS.stream().noneMatch(r::has)) throw new IllegalArgumentException(id + ": a reward of no known kind: " + r);
                rewards.add(r);
            }
        }
        String finish = o.has("finish") ? o.get("finish").getAsString() : "talk";
        if (!finish.equals("talk") && !finish.equals("auto")) throw new IllegalArgumentException(id + ": finish is \"talk\" or \"auto\"");
        return new QuestDef(id, kind, o.get("title"), o.get("text"), o.get("requires"), List.copyOf(tasks), List.copyOf(rewards), finish.equals("auto"),
                o.has("order") ? o.get("order").getAsInt() : place, repeat(id, o.get("repeat")));
    }

    /** "daily", "weekly", a number of seconds as text, or "" for a quest that is done once. */
    private static String repeat(String id, JsonElement e) {
        if (e == null || e.isJsonNull()) return "";
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) {
            long seconds = e.getAsLong();
            if (seconds < 1) throw new IllegalArgumentException(id + ": repeat is a number of seconds above 0");
            return Long.toString(seconds);
        }
        String r = e.isJsonPrimitive() ? e.getAsString() : "";
        if (!r.equals("daily") && !r.equals("weekly")) throw new IllegalArgumentException(id + ": repeat is \"daily\", \"weekly\" or a number of seconds");
        return r;
    }

    public boolean repeats() {
        return !repeat.isEmpty();
    }

    /**
     * Whether the player's run of the quest lets it be taken (what it requires is asked apart):
     * never taken, or a quest that repeats, finished, and its time to come again has come.
     */
    public boolean open(PlayerState.Quest q, long now, Clock clock) {
        if (q == null) return true;
        return repeats() && PlayerState.DONE.equals(q.state) && now >= clock.again(repeat, q.finished);
    }

    /** When a finished quest that repeats can be taken again (seconds since 1970), or 0. */
    public long again(PlayerState.Quest q, Clock clock) {
        return repeats() && q != null && PlayerState.DONE.equals(q.state) ? clock.again(repeat, q.finished) : 0;
    }

    /**
     * When a finished quest that repeats is on offer again (seconds since 1970): its time by the
     * clock, moved on to the first day of the next two weeks on which what it requires holds
     * (asked per day of the village's calendar, everything else as it is now). A quest for
     * Mondays that was done comes back on Monday, not tomorrow. 0 for a quest that does not
     * repeat or is not finished, and when no such day is in sight.
     */
    public long back(PlayerState.Quest q, Clock clock, long now, java.util.function.Predicate<java.time.LocalDate> requiresOn) {
        long at = again(q, clock);
        if (at <= 0) return 0;
        // its time has come but not what it requires: a later day may bring it
        if (at <= now) at = clock.nextDay(now);
        for (int i = 0; i < 14; i++) {
            if (requiresOn.test(clock.day(at))) return at;
            at = clock.nextDay(at);
        }
        return 0;
    }

    public Task task(String id) {
        for (Task t : tasks) if (t.id().equals(id)) return t;
        return null;
    }

    /** How far a task is, never more than it wants. */
    public static long progress(Task t, PlayerState.Quest q, Live live) {
        long n = switch (t.type()) {
            case "have" -> live.carried(t.str("item"));
            case "explore" -> live.seen(t.str("dimension"));
            case "counter" -> live.counter(t.str("name")) - (fresh(t) && q != null ? q.tasks.getOrDefault(base(t), 0L) : 0);
            default -> q == null ? 0 : q.tasks.getOrDefault(t.id(), 0L);
        };
        return Math.max(0, Math.min(t.count(), n));
    }

    public static boolean done(Task t, PlayerState.Quest q, Live live) {
        return progress(t, q, live) >= t.count();
    }

    /** Whether every task of a running quest is done. A quest without tasks is ready at once. */
    public boolean ready(PlayerState.Quest q, Live live) {
        if (q == null || !PlayerState.ACTIVE.equals(q.state)) return false;
        for (Task t : tasks) if (!done(t, q, live)) return false;
        return true;
    }

    /** A new run of this quest: nothing counted, and the counters of "fresh" tasks noted as they stand. */
    public PlayerState.Quest begin(Live live, long now) {
        PlayerState.Quest q = new PlayerState.Quest();
        q.started = now;
        for (Task t : tasks) if (fresh(t)) q.tasks.put(base(t), live.counter(t.str("name")));
        return q;
    }

    /** Adds to a counted task; returns how much of it was still wanted and is now counted. */
    public static long add(Task t, PlayerState.Quest q, long amount) {
        long have = q.tasks.getOrDefault(t.id(), 0L);
        long take = Math.max(0, Math.min(amount, t.count() - have));
        if (take > 0) q.tasks.put(t.id(), have + take);
        return take;
    }

    private static boolean fresh(Task t) {
        return t.type().equals("counter") && t.def().has("fresh") && t.def().get("fresh").getAsBoolean();
    }

    private static String base(Task t) {
        return t.id() + "#base";
    }
}
