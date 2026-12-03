package de.kronwerke.core.npc;

import java.io.InputStream;
import java.io.InputStreamReader;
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
 * each of them and each of its lines takes. The movements themselves are the client's; this
 * list (assets/kronwerke/npc/&lt;kind&gt;/acts.json, written by tools/npc/export.py with them) is
 * read from the mod's own file, which the server has as well.
 */
public final class NpcActs {
    /** Something a villager does by itself: a small moment or a big number, chosen by weight. */
    public record Idle(String name, int ticks, boolean big, int weight) {
    }

    private record Acts(List<Idle> idles, Map<String, Integer> ticks) {
    }

    private static final Map<String, Acts> KINDS = new HashMap<>();

    private NpcActs() {
    }

    private static synchronized Acts of(String kind) {
        return KINDS.computeIfAbsent(kind, k -> {
            List<Idle> idles = new ArrayList<>();
            Map<String, Integer> ticks = new HashMap<>();
            if (k.matches("[a-z0-9_]+")) {
                try (InputStream in = NpcActs.class.getResourceAsStream("/assets/kronwerke/npc/" + k + "/acts.json")) {
                    if (in != null) {
                        JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                        for (JsonElement e : o.getAsJsonArray("idles")) {
                            JsonObject i = e.getAsJsonObject();
                            Idle idle = new Idle(i.get("name").getAsString(), Math.round(i.get("seconds").getAsFloat() * 20), i.get("big").getAsBoolean(), i.get("weight").getAsInt());
                            idles.add(idle);
                            ticks.put("anim:" + idle.name(), idle.ticks());
                        }
                        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("lines").entrySet()) ticks.put("line:" + e.getKey(), Math.round(e.getValue().getAsFloat() * 20));
                    }
                } catch (Exception e) {
                    KronwerkeCore.LOGGER.warn("npc: cannot read the acts of {}", k, e);
                }
            }
            return new Acts(idles, ticks);
        });
    }

    /** How long an act ("line:x" or "anim:x") takes, in ticks; 0 if the list does not know it. */
    public static int ticks(String kind, String act) {
        return of(kind).ticks().getOrDefault(act, 0);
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
