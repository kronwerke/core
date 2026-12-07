package de.kronwerke.core.client.npc;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Reads a figure's lines.json (written by tools/npc/export.py): its scripted lines, each with a
 * movement of its own, and its phrases, which have none and bring the mouth to lay over the face
 * instead. What a phrase lacks (animation, lead, pages) is left empty.
 */
final class NpcLines {
    private NpcLines() {
    }

    /** The figure's name, its name per language of the game, and its lines; a line written wrong is handed to `bad` and left out, the others stay. */
    static NpcAssets.Lines read(JsonObject o, BiConsumer<String, RuntimeException> bad) {
        Map<String, NpcAssets.Line> lines = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("lines").entrySet()) {
            try {
                lines.put(e.getKey(), line(e.getValue().getAsJsonObject()));
            } catch (RuntimeException x) {
                bad.accept(e.getKey(), x);
            }
        }
        Map<String, String> names = new LinkedHashMap<>();
        if (o.get("names") instanceof JsonObject n) for (Map.Entry<String, JsonElement> e : n.entrySet()) names.put(e.getKey(), e.getValue().getAsString());
        return new NpcAssets.Lines(o.get("name").getAsString(), names, lines);
    }

    static NpcAssets.Line line(JsonObject l) {
        float[][] pages = l.has("pages") ? rows(l.get("pages")) : new float[0][];
        int[][] p = new int[pages.length][2];
        for (int i = 0; i < p.length; i++) p[i] = new int[] {(int) pages[i][0], (int) pages[i][1]};
        Map<String, String> texts = new LinkedHashMap<>();
        if (l.has("texts")) for (Map.Entry<String, JsonElement> t : l.getAsJsonObject("texts").entrySet()) texts.put(t.getKey(), t.getValue().getAsString());
        List<NpcAssets.Shown> mouth = new ArrayList<>();
        if (l.has("mouth")) {
            for (JsonElement s : l.getAsJsonArray("mouth")) {
                JsonArray pair = s.getAsJsonArray();
                mouth.add(new NpcAssets.Shown(pair.get(0).getAsFloat(), pair.get(1).isJsonNull() ? null : pair.get(1).getAsString()));
            }
        }
        return new NpcAssets.Line(l.has("voice") ? l.get("voice").getAsString() : "", l.has("animation") ? l.get("animation").getAsString() : null,
                l.has("lead") ? l.get("lead").getAsFloat() : 0f, l.get("text").getAsString(), texts, rows(l.get("words")), p, mouth,
                l.has("moment") ? l.get("moment").getAsString() : null);
    }

    private static float[][] rows(JsonElement e) {
        JsonArray a = e.getAsJsonArray();
        float[][] out = new float[a.size()][];
        for (int i = 0; i < out.length; i++) {
            JsonArray row = a.get(i).getAsJsonArray();
            out[i] = new float[row.size()];
            for (int j = 0; j < row.size(); j++) out[i][j] = row.get(j).getAsFloat();
        }
        return out;
    }
}
