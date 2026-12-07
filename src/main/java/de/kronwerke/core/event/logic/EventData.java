package de.kronwerke.core.event.logic;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

/**
 * The scavenger hunt's data as the files in kronwerke/event/ give it (docs/EVENT.md): the
 * rules of the evening, the stations with their riddles, the spots of the little tasks a
 * player gets while nobody is free, and the treasure. Read in one go and swapped as a whole;
 * a file that does not read is left out and named, the rest goes on. Nothing here touches
 * the game, so it is tested without one.
 */
public record EventData(Rules rules, List<Station> stations, List<Spot> spots, Treasure treasure, List<String> problems) {
    public static final EventData EMPTY = new EventData(Rules.DEFAULT, List.of(), List.of(), Treasure.NONE, List.of());

    /** A place in a dimension. */
    public record Pos(String dim, double x, double y, double z) {
        /** Blocks between two places on the ground; another dimension is very far. */
        public double distance(Pos o) {
            if (o == null) return 1e6;
            double dx = x - o.x, dz = z - o.z;
            return Math.sqrt(dx * dx + dz * dz) + (dim.equals(o.dim) ? 0 : 1e5);
        }

        /** Within so many blocks, counting height too, so a station on a tower is not reached from its foot. */
        public boolean within(Pos o, double r) {
            if (o == null || !dim.equals(o.dim)) return false;
            double dx = x - o.x, dy = (y - o.y) * 0.5, dz = z - o.z;
            return dx * dx + dy * dy + dz * dz <= r * r;
        }

        static Pos parse(JsonElement e, String defaultDim) {
            if (e instanceof JsonArray a && a.size() >= 3) return new Pos(defaultDim, a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
            if (e instanceof JsonObject o) {
                return new Pos(o.has("dim") ? o.get("dim").getAsString() : defaultDim, o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble());
            }
            throw new IllegalArgumentException("a position is [x, y, z] or {\"dim\", \"x\", \"y\", \"z\"}");
        }

        public JsonObject json() {
            JsonObject o = new JsonObject();
            o.addProperty("dim", dim);
            o.addProperty("x", Math.round(x * 10) / 10.0);
            o.addProperty("y", Math.round(y * 10) / 10.0);
            o.addProperty("z", Math.round(z * 10) / 10.0);
            return o;
        }
    }

    /** The timings of the evening, in seconds unless named otherwise. */
    public record Rules(JsonElement title, int minutes, int finaleAt, int waitForPartner, int trioAfter, int trioWindow, int arriveTimeout, int openWait,
            int travelTimeout, int hintAfter, int solutionAfter, int soloRadius, int soloMax, int repeatAfter, int revisitAfter, int afkAfter,
            double walkSpeed, double stationRadius, int arrowAfter, String pieceItem, String soloReward, List<String> onStart, Pos lobby, List<String> exclude,
            boolean bench, int planned) {
        public static final Rules DEFAULT = new Rules(new JsonPrimitive("Winterjagd"), 90, 75, 20, 20, 60, 90, 20, 360, 240, 480, 40, 180, 180, 90, 120,
                4.0, 6, 120, "minecraft:amethyst_shard", "minecraft:cookie", List.of(), null, List.of(), true, 16);

        static Rules parse(JsonObject o) {
            Rules d = DEFAULT;
            List<String> onStart = new ArrayList<>();
            if (o.get("on_start") instanceof JsonArray a) a.forEach(c -> onStart.add(c.getAsString()));
            return new Rules(o.has("title") ? o.get("title") : d.title, num(o, "minutes", d.minutes, 5, 600), num(o, "finale_at", d.finaleAt, 0, 600),
                    num(o, "wait_for_partner", d.waitForPartner, 0, 600), num(o, "trio_after", d.trioAfter, 0, 600), num(o, "trio_window", d.trioWindow, 0, 600),
                    num(o, "arrive_timeout", d.arriveTimeout, 10, 900), num(o, "open_wait", d.openWait, 0, 600), num(o, "travel_timeout", d.travelTimeout, 30, 3600),
                    num(o, "hint_after", d.hintAfter, 0, 3600), num(o, "solution_after", d.solutionAfter, 10, 7200), num(o, "solo_radius", d.soloRadius, 5, 500),
                    num(o, "solo_max", d.soloMax, 20, 1800), num(o, "repeat_after", d.repeatAfter, 0, 3600), num(o, "revisit_after", d.revisitAfter, 0, 3600),
                    num(o, "afk_after", d.afkAfter, 20, 3600), o.has("walk_speed") ? Math.max(1, o.get("walk_speed").getAsDouble()) : d.walkSpeed,
                    o.has("station_radius") ? Math.max(2, o.get("station_radius").getAsDouble()) : d.stationRadius, num(o, "arrow_after", d.arrowAfter, 0, 3600),
                    o.has("piece_item") ? o.get("piece_item").getAsString() : d.pieceItem, o.has("solo_reward") ? o.get("solo_reward").getAsString() : d.soloReward,
                    List.copyOf(onStart), o.has("lobby") ? Pos.parse(o.get("lobby"), "minecraft:overworld") : null, strings(o.get("exclude")),
                    !o.has("bench") || o.get("bench").getAsBoolean(), num(o, "stations_planned", d.planned, 1, 200));
        }

        private static int num(JsonObject o, String key, int def, int min, int max) {
            return o.has(key) ? Math.max(min, Math.min(max, o.get(key).getAsInt())) : def;
        }
    }

    /** One part of a riddle: what one player sees, and an item that player is handed for it (an item spec, or empty). */
    public record Piece(JsonElement text, String give, int count) {
    }

    /** A riddle of a station: one piece per role, what counts as the answer, a hint and the solution. */
    public record Riddle(List<Piece> pieces, List<String> answers, JsonElement hint, JsonElement solution) {
        public boolean accepts(String answer) {
            String a = normalize(answer);
            if (a.isEmpty()) return false;
            for (String ok : answers) if (normalize(ok).equals(a)) return true;
            return false;
        }
    }

    /** A station: where it is, the place riddles that lead to it, and its riddles. */
    public record Station(String id, JsonElement name, Pos pos, double radius, List<JsonElement> clues, List<Riddle> riddles) {
    }

    /** A spot of a little task: a snippet hidden there, found within a few blocks. */
    public record Spot(String id, Pos pos, JsonElement text) {
    }

    /** The place where every trail ends. pieces are the words the players carry, one each, in order. */
    public record Treasure(Pos pos, double radius, List<JsonElement> clues, List<JsonElement> pieces, JsonElement opened, List<String> onOpen, String reward) {
        public static final Treasure NONE = new Treasure(null, 8, List.of(), List.of(), null, List.of(), "");
    }

    /** An answer as it is compared: small letters, umlauts written out, nothing but letters and digits. */
    public static String normalize(String s) {
        if (s == null) return "";
        String t = s.toLowerCase(Locale.ROOT).replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss");
        StringBuilder b = new StringBuilder();
        for (char c : t.toCharArray()) if ((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')) b.append(c);
        return b.toString();
    }

    public Station station(String id) {
        for (Station s : stations) if (s.id().equals(id)) return s;
        return null;
    }

    /** Reads the folder: event.json, stations/*.json, snippets.json, treasure.json. A missing folder is no data. */
    public static EventData read(Path root) {
        if (!Files.isDirectory(root)) return EMPTY;
        List<String> problems = new ArrayList<>();
        Rules rules = Rules.DEFAULT;
        JsonObject ev = object(root.resolve("event.json"), problems);
        if (ev != null) {
            try {
                rules = Rules.parse(ev);
            } catch (RuntimeException e) {
                problems.add("event.json: " + e.getMessage());
            }
        }
        String dim = rules.lobby() != null ? rules.lobby().dim() : "minecraft:overworld";
        List<Station> stations = new ArrayList<>();
        Path dir = root.resolve("stations");
        if (Files.isDirectory(dir)) {
            List<Path> files = new ArrayList<>();
            try (Stream<Path> list = Files.list(dir)) {
                list.filter(p -> p.getFileName().toString().endsWith(".json")).sorted(Comparator.comparing(p -> p.getFileName().toString())).forEach(files::add);
            } catch (Exception e) {
                problems.add("cannot list " + dir + ": " + e);
            }
            for (Path f : files) {
                JsonObject o = object(f, problems);
                if (o == null) continue;
                String id = f.getFileName().toString().replaceFirst("\\.json$", "");
                try {
                    stations.add(station(id, o, dim, problems));
                } catch (RuntimeException e) {
                    problems.add("stations/" + f.getFileName() + " is left out: " + e.getMessage());
                }
            }
        }
        List<Spot> spots = new ArrayList<>();
        JsonObject sn = object(root.resolve("snippets.json"), problems);
        if (sn != null && sn.get("spots") instanceof JsonArray a) {
            for (int i = 0; i < a.size(); i++) {
                try {
                    JsonObject o = a.get(i).getAsJsonObject();
                    spots.add(new Spot(o.has("id") ? o.get("id").getAsString() : "spot" + i, Pos.parse(o.get("pos"), dim), o.get("text")));
                } catch (RuntimeException e) {
                    problems.add("snippets.json: spot " + i + " is left out: " + e.getMessage());
                }
            }
        }
        Treasure treasure = Treasure.NONE;
        JsonObject tr = object(root.resolve("treasure.json"), problems);
        if (tr != null) {
            try {
                treasure = new Treasure(Pos.parse(tr.get("pos"), dim), tr.has("radius") ? tr.get("radius").getAsDouble() : 8, texts(tr.get("clues")),
                        texts(tr.get("pieces")), tr.get("opened"), strings(tr.get("on_open")), tr.has("reward") ? tr.get("reward").getAsString() : "");
                if (treasure.clues().isEmpty()) problems.add("treasure.json has no clues: the players are told only to come");
            } catch (RuntimeException e) {
                problems.add("treasure.json is left out: " + e.getMessage());
            }
        } else {
            problems.add("treasure.json is missing: there is no finale");
        }
        return new EventData(rules, List.copyOf(stations), List.copyOf(spots), treasure, List.copyOf(problems));
    }

    static Station station(String id, JsonObject o, String dim, List<String> problems) {
        if (!id.matches("[a-z0-9_]+")) throw new IllegalArgumentException("a station's name has small letters, digits and _ only");
        Pos pos = Pos.parse(o.get("pos"), dim);
        List<JsonElement> clues = texts(o.get("clues"));
        if (clues.isEmpty()) problems.add("station " + id + " has no clue that leads to it");
        List<Riddle> riddles = new ArrayList<>();
        if (o.get("riddles") instanceof JsonArray a) {
            for (int i = 0; i < a.size(); i++) {
                JsonObject r = a.get(i).getAsJsonObject();
                List<Piece> pieces = new ArrayList<>();
                if (r.get("pieces") instanceof JsonArray ps) {
                    for (JsonElement pe : ps) {
                        if (pe instanceof JsonObject po && po.has("text")) {
                            pieces.add(new Piece(po.get("text"), po.has("give") ? po.get("give").getAsString() : "", po.has("count") ? po.get("count").getAsInt() : 1));
                        } else {
                            pieces.add(new Piece(pe, "", 0));
                        }
                    }
                }
                List<String> answers = strings(r.get("answers"));
                if (pieces.size() < 2) problems.add("station " + id + ", riddle " + (i + 1) + ": a riddle needs a piece for each of two players");
                if (answers.isEmpty()) problems.add("station " + id + ", riddle " + (i + 1) + " has no answer: only the solution after the time ends it");
                riddles.add(new Riddle(List.copyOf(pieces), answers, r.get("hint"), r.get("solution")));
            }
        }
        if (riddles.isEmpty()) throw new IllegalArgumentException("no riddles");
        double radius = o.has("radius") ? Math.max(2, o.get("radius").getAsDouble()) : -1;
        return new Station(id, o.has("name") ? o.get("name") : new JsonPrimitive(id), pos, radius, List.copyOf(clues), List.copyOf(riddles));
    }

    private static List<JsonElement> texts(JsonElement e) {
        List<JsonElement> out = new ArrayList<>();
        if (e instanceof JsonArray a) a.forEach(out::add);
        else if (e != null && !e.isJsonNull()) out.add(e);
        return List.copyOf(out);
    }

    private static List<String> strings(JsonElement e) {
        List<String> out = new ArrayList<>();
        if (e instanceof JsonArray a) a.forEach(x -> out.add(x.getAsString()));
        else if (e != null && e.isJsonPrimitive()) out.add(e.getAsString());
        return List.copyOf(out);
    }

    private static JsonObject object(Path file, List<String> problems) {
        if (!Files.isRegularFile(file)) return null;
        try {
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            problems.add(file.getFileName() + " does not read: " + e.getMessage());
            return null;
        }
    }
}
