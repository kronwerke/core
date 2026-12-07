package de.kronwerke.core.npc;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import de.kronwerke.core.KronwerkeCore;
import net.minecraft.util.RandomSource;

/**
 * What the server knows of a villager's movements: which it may do by itself, and how long
 * each of them and each of its lines takes. The movements themselves are drawn by the games;
 * this list (acts.json among the villager's files on the server, written by tools/npc/export.py
 * with them, see NpcStore) is all the server reads of them. Of lines.json it reads the
 * villager's name, for what the server says about it, and how long the lines without a
 * movement of their own take, which are said over what the figure does.
 */
public final class NpcActs {
    /** Something a villager does by itself: a small moment or a big number, chosen by weight. */
    public record Idle(String name, int ticks, boolean big, int weight) {
    }

    private record Acts(List<Idle> idles, Map<String, Integer> ticks, Map<String, Integer> said, String name, Map<String, List<String>> gestures,
            Map<String, List<String>> phrases) {
    }

    private static final Map<String, Acts> KINDS = new HashMap<>();

    private NpcActs() {
    }

    /** The files changed (NpcStore.reload): every list is read again when next asked for. */
    static synchronized void forget() {
        KINDS.clear();
    }

    private static synchronized Acts of(String kind) {
        return KINDS.computeIfAbsent(kind, k -> {
            List<Idle> idles = new ArrayList<>();
            Map<String, Integer> ticks = new HashMap<>(), said = new HashMap<>();
            Map<String, List<String>> gestures = new HashMap<>(), phrases = new HashMap<>();
            String name = null;
            if (k.matches("[a-z0-9_]+")) {
                try {
                    byte[] file = NpcStore.read(k, "acts.json");
                    if (file != null) {
                        JsonObject o = JsonParser.parseString(new String(file, StandardCharsets.UTF_8)).getAsJsonObject();
                        for (JsonElement e : o.getAsJsonArray("idles")) {
                            JsonObject i = e.getAsJsonObject();
                            Idle idle = new Idle(i.get("name").getAsString(), Math.round(i.get("seconds").getAsFloat() * 20), i.get("big").getAsBoolean(), i.get("weight").getAsInt());
                            idles.add(idle);
                            ticks.put("anim:" + idle.name(), idle.ticks());
                        }
                        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("lines").entrySet()) ticks.put("line:" + e.getKey(), Math.round(e.getValue().getAsFloat() * 20));
                        // the gestures for the moments of a conversation, played like idles
                        if (o.get("gestures") instanceof JsonObject g) {
                            for (Map.Entry<String, JsonElement> m : g.entrySet()) {
                                for (JsonElement e : m.getValue().getAsJsonArray()) {
                                    JsonObject i = e.getAsJsonObject();
                                    String n = i.get("name").getAsString();
                                    ticks.put("anim:" + n, Math.round(i.get("seconds").getAsFloat() * 20));
                                    gestures.computeIfAbsent(m.getKey(), x -> new ArrayList<>()).add(n);
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    KronwerkeCore.LOGGER.warn("npc: cannot read the acts of {}", k, e);
                }
                try {
                    byte[] file = NpcStore.read(k, "lines.json");
                    if (file != null) {
                        JsonObject o = JsonParser.parseString(new String(file, StandardCharsets.UTF_8)).getAsJsonObject();
                        if (o.has("name")) name = o.get("name").getAsString();
                        if (o.get("lines") instanceof JsonObject lines) {
                            for (Map.Entry<String, JsonElement> e : lines.entrySet()) {
                                JsonObject l = e.getValue().getAsJsonObject();
                                if (!l.has("animation") && l.has("seconds")) said.put(e.getKey(), Math.round(l.get("seconds").getAsFloat() * 20));
                                if (l.has("moment")) phrases.computeIfAbsent(l.get("moment").getAsString(), x -> new ArrayList<>()).add(e.getKey());
                            }
                        }
                    }
                } catch (Exception e) {
                    KronwerkeCore.LOGGER.warn("npc: cannot read the lines of {}", k, e);
                }
            }
            return new Acts(idles, ticks, said, name, gestures, phrases);
        });
    }

    /** The villager's name as its files on the server have it (the one its speech box shows); null if there is none. */
    public static String name(String kind) {
        return of(kind).name();
    }

    /** How long an act ("line:x" or "anim:x") takes, in ticks; 0 if the list does not know it. */
    public static int ticks(String kind, String act) {
        return of(kind).ticks().getOrDefault(act, 0);
    }

    /** How long a line without a movement of its own takes to say, in ticks; 0 if there is no such line. */
    public static int saidTicks(String kind, String line) {
        return of(kind).said().getOrDefault(line, 0);
    }

    /** The kind's gestures for a moment of a conversation (approach, greet, give, done, refuse, farewell); empty if it has none. */
    public static List<String> gestures(String kind, String moment) {
        return of(kind).gestures().getOrDefault(moment, List.of());
    }

    /** The kind's recorded phrases for a moment ("first" is the first meeting's greeting); empty if none is recorded. */
    public static List<String> phrases(String kind, String moment) {
        return of(kind).phrases().getOrDefault(moment, List.of());
    }

    /** One of the kind's small moments or big numbers by weight, not the one named; null if there is none. */
    public static Idle pick(String kind, boolean big, String not, RandomSource random) {
        int sum = 0;
        for (Idle i : of(kind).idles()) if (i.big() == big && !i.name().equals(not)) sum += i.weight();
        if (sum == 0) {
            for (Idle i : of(kind).idles()) if (i.big() == big) return i;        // the only one there is
            return null;
        }
        int at = random.nextInt(sum);
        for (Idle i : of(kind).idles()) {
            if (i.big() != big || i.name().equals(not)) continue;
            at -= i.weight();
            if (at < 0) return i;
        }
        return null;
    }
}
