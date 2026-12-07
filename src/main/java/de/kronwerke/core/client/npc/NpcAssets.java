package de.kronwerke.core.client.npc;

import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import de.kronwerke.core.KronwerkeCore;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * What a villager is made of: the model (bones and boxes) with its texture, its animations
 * (angles, shifts and sizes per bone, twenty samples a second) and its lines. The files are
 * written by tools/npc/export.py from the same data the previews are drawn from, lie on the
 * server and come from there (NpcFiles); this class only reads them. Everything is read when
 * first asked for and forgotten whenever a file has come or the server's list changed.
 */
public final class NpcAssets {
    /** A bone: where it hinges, how it stands at rest, what never stops swaying (per axis: offset, swing, speed, phase) and whether it stays upright in the world. */
    public record Bone(String name, int parent, float[] pivot, float[] rest, float[][] sway, float[] upright) {
    }

    /**
     * A box: its corner and size in the model's units and where each of its six faces lies on the texture (front, back, right, left, top, bottom).
     * A box with a group is drawn only while an animation names it for that group: the eyes and mouths that take turns, and what she conjures.
     */
    public record Cube(int bone, String name, float[] from, float[] size, float[][] uv, boolean glow, String group) {
    }

    public record Model(ResourceLocation texture, float textureSize, List<Bone> bones, List<Cube> cubes, Map<String, Integer> index) {
    }

    public record Shown(float time, String name) {
    }

    public record Anim(float seconds, float rate, Map<Integer, float[][]> rots, Map<Integer, float[][]> moves, Map<Integer, float[][]> sizes, Map<String, List<Shown>> shown,
            Map<String, float[]> values) {
        /** A sampled track at a moment, between its two nearest samples. */
        public static void sample(float[][] track, float at, float[] out) {
            float f = Math.max(0, Math.min(track.length - 1, at));
            int i = (int) f;
            int j = Math.min(track.length - 1, i + 1);
            float k = f - i;
            for (int c = 0; c < 3; c++) out[c] = track[i][c] + (track[j][c] - track[i][c]) * k;
        }

        public float value(String name, float seconds) {
            float[] v = values.get(name);
            if (v == null || v.length == 0) return 0;
            float f = Math.max(0, Math.min(v.length - 1, seconds * rate));
            int i = (int) f;
            int j = Math.min(v.length - 1, i + 1);
            return v[i] + (v[j] - v[i]) * (f - i);
        }

        /** Which box of a group is to be seen at a moment, or null. */
        public String shown(String group, float seconds) {
            List<Shown> list = shown.get(group);
            String now = null;
            if (list != null) for (Shown s : list) if (s.time <= seconds + 1e-4f) now = s.name;
            return now;
        }
    }

    /** A spoken line: the file of its voice, the animation that goes with it, when the voice sets in, and when each word is said. */
    public record Line(String voice, String animation, float lead, String text, float[][] words, int[][] pages) {
    }

    public record Lines(String name, Map<String, Line> lines) {
    }

    private static final Map<String, Optional<Model>> MODELS = new HashMap<>();
    private static final Map<String, Optional<Anim>> ANIMS = new HashMap<>();
    private static final Map<String, Optional<Lines>> LINES = new HashMap<>();
    private static final Map<String, Optional<Picture>> PICTURES = new HashMap<>();
    private static final List<ResourceLocation> TEXTURES = new ArrayList<>();

    private NpcAssets() {
    }

    public static void forget() {
        MODELS.clear();
        ANIMS.clear();
        LINES.clear();
        PICTURES.clear();
        for (ResourceLocation t : TEXTURES) Minecraft.getInstance().getTextureManager().release(t);
        TEXTURES.clear();
    }

    public static Model model(String kind) {
        return MODELS.computeIfAbsent(kind, k -> Optional.ofNullable(read(k, "model.json")).map(o -> model(k, o))).orElse(null);
    }

    public static Anim anim(String kind, String name) {
        Model m = model(kind);
        if (m == null) return null;
        return ANIMS.computeIfAbsent(kind + "/" + name, k -> Optional.ofNullable(read(kind, "anim/" + name + ".json")).map(o -> anim(m, o))).orElse(null);
    }

    public static Lines lines(String kind) {
        return LINES.computeIfAbsent(kind, k -> Optional.ofNullable(read(k, "lines.json")).map(NpcAssets::lines)).orElse(null);
    }

    /** A villager's file as the server sent it; null while it has not come. */
    private static JsonObject read(String kind, String name) {
        Path file = NpcFiles.file(kind, name);
        if (file == null) return null;
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        } catch (Exception e) {
            KronwerkeCore.LOGGER.warn("npc: cannot read {} of {}", name, kind, e);
            return null;
        }
    }

    /** A picture of a villager and its size in pixels. */
    public record Picture(ResourceLocation texture, int width, int height) {
    }

    /**
     * One of a villager's pictures for the journal (face.png, figure.png; tools/npc/export.py writes them), known to
     * the game under a name of its own; null while the file has not come or if the server has none.
     */
    public static Picture picture(String kind, String file) {
        return PICTURES.computeIfAbsent(kind + "/" + file, k -> Optional.ofNullable(load(kind, file))).orElse(null);
    }

    /** The figure's texture out of its file; null while the file has not come. */
    private static ResourceLocation texture(String kind) {
        Picture p = load(kind, "texture.png");
        return p == null ? null : p.texture();
    }

    private static Picture load(String kind, String file) {
        Path path = NpcFiles.file(kind, file);
        String hash = NpcFiles.hash(kind, file);
        if (path == null || hash == null) return null;
        try (InputStream in = Files.newInputStream(path)) {
            String base = file.substring(0, file.lastIndexOf('.'));
            ResourceLocation name = ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "npc_sent/" + kind + "_" + base + "_" + hash.substring(0, 12));
            NativeImage image = NativeImage.read(in);
            int w = image.getWidth(), h = image.getHeight();
            Minecraft.getInstance().getTextureManager().register(name, new DynamicTexture(image));
            TEXTURES.add(name);
            return new Picture(name, w, h);
        } catch (Exception e) {
            KronwerkeCore.LOGGER.warn("npc: cannot read {} of {}", file, kind, e);
            return null;
        }
    }

    private static float[] floats(JsonElement e) {
        JsonArray a = e.getAsJsonArray();
        float[] out = new float[a.size()];
        for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsFloat();
        return out;
    }

    private static float[][] rows(JsonElement e) {
        JsonArray a = e.getAsJsonArray();
        float[][] out = new float[a.size()][];
        for (int i = 0; i < out.length; i++) out[i] = floats(a.get(i));
        return out;
    }

    private static Model model(String kind, JsonObject o) {
        ResourceLocation texture = texture(kind);
        if (texture == null) return null;           // no figure without its skin
        Map<String, Integer> index = new HashMap<>();
        List<Bone> bones = new ArrayList<>();
        JsonObject sway = o.getAsJsonObject("sway"), upright = o.getAsJsonObject("upright");
        for (JsonElement e : o.getAsJsonArray("bones")) {
            JsonObject b = e.getAsJsonObject();
            String name = b.get("name").getAsString();
            int parent = b.get("parent").isJsonNull() ? -1 : index.get(b.get("parent").getAsString());
            float[][] sw = null;
            if (sway != null && sway.has(name)) {
                sw = new float[3][];
                JsonObject axes = sway.getAsJsonObject(name);
                for (int i = 0; i < 3; i++) if (axes.has("xyz".substring(i, i + 1))) sw[i] = floats(axes.get("xyz".substring(i, i + 1)));
            }
            index.put(name, bones.size());
            bones.add(new Bone(name, parent, floats(b.get("pivot")), floats(b.get("rest")), sw, upright != null && upright.has(name) ? floats(upright.get(name)) : null));
        }
        List<Cube> cubes = new ArrayList<>();
        for (JsonElement e : o.getAsJsonArray("cubes")) {
            JsonObject c = e.getAsJsonObject();
            cubes.add(new Cube(index.get(c.get("bone").getAsString()), c.get("name").getAsString(), floats(c.get("from")), floats(c.get("size")), rows(c.get("uv")),
                    c.get("glow").getAsBoolean(), c.get("group").isJsonNull() ? null : c.get("group").getAsString()));
        }
        return new Model(texture, o.get("texture").getAsFloat(), bones, cubes, index);
    }

    private static Anim anim(Model m, JsonObject o) {
        Map<Integer, float[][]> rots = new HashMap<>(), moves = new HashMap<>(), sizes = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("bones").entrySet()) if (m.index.containsKey(e.getKey())) rots.put(m.index.get(e.getKey()), rows(e.getValue()));
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("moves").entrySet()) if (m.index.containsKey(e.getKey())) moves.put(m.index.get(e.getKey()), rows(e.getValue()));
        if (o.has("sizes")) for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("sizes").entrySet()) if (m.index.containsKey(e.getKey())) sizes.put(m.index.get(e.getKey()), rows(e.getValue()));
        Map<String, List<Shown>> shown = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("shown").entrySet()) {
            List<Shown> list = new ArrayList<>();
            for (JsonElement s : e.getValue().getAsJsonArray()) {
                JsonArray pair = s.getAsJsonArray();
                list.add(new Shown(pair.get(0).getAsFloat(), pair.get(1).isJsonNull() ? null : pair.get(1).getAsString()));
            }
            shown.put(e.getKey(), list);
        }
        Map<String, float[]> values = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("values").entrySet()) values.put(e.getKey(), floats(e.getValue()));
        return new Anim(o.get("seconds").getAsFloat(), o.get("rate").getAsFloat(), rots, moves, sizes, shown, values);
    }

    private static Lines lines(JsonObject o) {
        Map<String, Line> lines = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("lines").entrySet()) {
            JsonObject l = e.getValue().getAsJsonObject();
            float[][] pages = rows(l.get("pages"));
            int[][] p = new int[pages.length][2];
            for (int i = 0; i < p.length; i++) p[i] = new int[] {(int) pages[i][0], (int) pages[i][1]};
            lines.put(e.getKey(), new Line(l.has("voice") ? l.get("voice").getAsString() : "", l.get("animation").getAsString(),
                    l.get("lead").getAsFloat(), l.get("text").getAsString(), rows(l.get("words")), p));
        }
        return new Lines(o.get("name").getAsString(), lines);
    }
}
