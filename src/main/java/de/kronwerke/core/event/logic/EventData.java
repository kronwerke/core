package de.kronwerke.core.event.logic;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

/**
 * The scavenger hunt's data as the files in kronwerke/event/ give it (docs/EVENT.md): the
 * rules of the evening, the stations (boxes in a void world, each with its train car, its
 * door and its puzzles), the train cars the rides run in, and the treasure. Read in one go
 * and swapped as a whole; a file that does not read is left out and named, the rest goes on.
 * Nothing here touches the game, so it is tested without one.
 */
public record EventData(Rules rules, List<Station> stations, Trains trains, Treasure treasure, List<String> problems, Lobby lobby) {
    public EventData(Rules rules, List<Station> stations, Trains trains, Treasure treasure, List<String> problems) {
        this(rules, stations, trains, treasure, problems, Lobby.NONE);
    }

    /**
     * The lobby's building (lobby.json): the function that places it and from where, and the area
     * the players may walk in before the finale, as boxes (two corners each); none: everywhere.
     */
    public record Lobby(String build, Pos origin, List<double[]> area) {
        public static final Lobby NONE = new Lobby("", null, List.of());

        static Lobby parse(JsonObject o, String dim) {
            Pos origin = o.has("origin") ? Pos.parse(o.get("origin"), dim) : null;
            return new Lobby(origin != null && o.has("build") ? o.get("build").getAsString() : "", origin, boxes(o.get("area")));
        }

        /** Whether a place belongs to the lobby's scene at all (the area there holds only who is in it). */
        public boolean scene(Pos spawn, Pos at) {
            return !area.isEmpty() && spawn != null && at.dim().equals(spawn.dim()) && Math.abs(at.x() - spawn.x()) < 200 && Math.abs(at.z() - spawn.z()) < 260;
        }
    }

    /** Boxes, two corners each: [[[x, y, z], [x, y, z]], ...]. */
    static List<double[]> boxes(JsonElement o) {
        List<double[]> out = new ArrayList<>();
        if (o instanceof JsonArray a) {
            for (JsonElement e : a) {
                JsonArray p = e.getAsJsonArray().get(0).getAsJsonArray(), q = e.getAsJsonArray().get(1).getAsJsonArray();
                double[] b = new double[6];
                for (int i = 0; i < 3; i++) {
                    b[i] = Math.min(p.get(i).getAsDouble(), q.get(i).getAsDouble());
                    b[i + 3] = Math.max(p.get(i).getAsDouble(), q.get(i).getAsDouble());
                }
                out.add(b);
            }
        }
        return List.copyOf(out);
    }

    /** Whether a place is in one of the boxes; no boxes: everywhere. */
    public static boolean holds(List<double[]> area, double x, double y, double z) {
        if (area.isEmpty()) return true;
        for (double[] b : area) if (x >= b[0] && y >= b[1] && z >= b[2] && x <= b[3] && y <= b[4] && z <= b[5]) return true;
        return false;
    }

    /** The dimension of the event world, where every position is unless it names another (the pack's void world). */
    public static final String DEFAULT_DIM = "kronwerke:testworld";
    public static final EventData EMPTY = new EventData(Rules.DEFAULT, List.of(), Trains.NONE, Treasure.NONE, List.of());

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
    public record Rules(JsonElement title, int minutes, int finaleAt, int trioAfter, int trioWindow, int arriveTimeout, int travelTimeout, int hintAfter,
            int hint2After, int solutionAfter, int repeatAfter, int revisitAfter, int afkAfter, int minRide, int rideMax, int holdMax, int boardTimeout, int lobbyBoardTimeout,
            String pieceItem, List<String> onStart, Pos lobby, List<String> exclude, boolean bench, int planned, boolean voice, boolean scenery, double sceneSpeed, CarShape car,
            String carTemplate, String lobbyTemplate, int skipAfter, String opens) {
        public static final Rules DEFAULT = new Rules(new JsonPrimitive("Winterjagd"), 90, 75, 20, 60, 90, 360, 240, 360, 480, 180, 90, 120, 30, 120, 90, 60, 120,
                "minecraft:amethyst_shard", List.of(), null, List.of(), true, 16, true, true, 12, CarShape.DEFAULT, "kwevent:car", "kwevent:lobby", 150, "");

        public static Rules parse(JsonObject o) {
            Rules d = DEFAULT;
            List<String> onStart = new ArrayList<>();
            if (o.get("on_start") instanceof JsonArray a) a.forEach(c -> onStart.add(c.getAsString()));
            CarShape car = d.car;
            if (o.get("car") instanceof JsonObject c) {
                List<Integer> exits = new ArrayList<>();
                if (c.get("exits") instanceof JsonArray ex) ex.forEach(x -> exits.add(x.getAsInt()));
                car = new CarShape(num(c, "half_width", d.car.halfWidth(), 0, 8), num(c, "half_length", d.car.halfLength(), 1, 24), num(c, "height", d.car.height(), 2, 8),
                        num(c, "door_across", d.car.doorAcross(), -9, 9), num(c, "entry", d.car.entry(), -24, 24), exits.isEmpty() ? d.car.exits() : List.copyOf(exits));
            }
            return new Rules(o.has("title") ? o.get("title") : d.title, num(o, "minutes", d.minutes, 5, 600), num(o, "finale_at", d.finaleAt, 0, 600),
                    num(o, "trio_after", d.trioAfter, 0, 600), num(o, "trio_window", d.trioWindow, 0, 600), num(o, "arrive_timeout", d.arriveTimeout, 10, 900),
                    num(o, "travel_timeout", d.travelTimeout, 30, 3600), num(o, "hint1_after", num(o, "hint_after", d.hintAfter, 0, 3600), 0, 3600), num(o, "hint2_after", d.hint2After, 0, 3600),
                    num(o, "solution_after", d.solutionAfter, 10, 7200),
                    num(o, "repeat_after", d.repeatAfter, 0, 3600), num(o, "revisit_after", d.revisitAfter, 0, 3600), num(o, "afk_after", d.afkAfter, 20, 3600),
                    num(o, "min_ride", d.minRide, 3, 600), num(o, "ride_max", d.rideMax, 10, 3600), num(o, "hold_max", d.holdMax, 0, 3600),
                    num(o, "board_timeout", d.boardTimeout, 5, 3600), num(o, "lobby_board_timeout", d.lobbyBoardTimeout, 5, 3600),
                    o.has("piece_item") ? o.get("piece_item").getAsString() : d.pieceItem, List.copyOf(onStart),
                    o.has("lobby") ? Pos.parse(o.get("lobby"), DEFAULT_DIM) : null, strings(o.get("exclude")),
                    !o.has("bench") || o.get("bench").getAsBoolean(), num(o, "stations_planned", d.planned, 1, 200),
                    !o.has("voice") || o.get("voice").getAsBoolean(), !o.has("scenery") || o.get("scenery").getAsBoolean(),
                    o.has("scenery_speed") ? Math.max(1, Math.min(60, o.get("scenery_speed").getAsDouble())) : d.sceneSpeed, car,
                    o.has("car_template") ? o.get("car_template").getAsString() : d.carTemplate, o.has("lobby_template") ? o.get("lobby_template").getAsString() : d.lobbyTemplate,
                    num(o, "skip_after", d.skipAfter, 0, 7200), o.has("opens") ? o.get("opens").getAsString().trim() : d.opens);
        }

        private static int num(JsonObject o, String key, int def, int min, int max) {
            return o.has(key) ? Math.max(min, Math.min(max, o.get(key).getAsInt())) : def;
        }
    }

    /**
     * The inside of a train car, in blocks around its anchor (the floor block in the middle of
     * the car): halfWidth to each side, halfLength to the front and the back, height of air
     * above the floor; and its doors, all in the wall at doorAcross (to the side, negative is
     * the station's side): the entry in the middle of the car (along "entry") and the two
     * personal exits (along "exits"). Every car of the evening is built the same: the defaults
     * are the car of the event's car.nbt (13 long, 7 wide, 5 high, doors at 2, 6 and 10).
     */
    public record CarShape(int halfWidth, int halfLength, int height, int doorAcross, int entry, List<Integer> exits) {
        public static final CarShape DEFAULT = new CarShape(2, 5, 3, -3, 0, List.of(-4, 4));
    }

    /**
     * A train car in the world: the anchor (the floor block in its middle) and which way its
     * front looks, 0 south, 1 west, 2 north, 3 east (the game's order).
     */
    public record Car(Pos anchor, int facing) {
        static Car parse(JsonElement e, String dim) {
            JsonObject o = e.getAsJsonObject();
            return new Car(Pos.parse(o, dim), EventData.facing(o.has("facing") ? o.get("facing").getAsString() : "south"));
        }

        public JsonObject json() {
            JsonObject o = anchor.json();
            o.addProperty("facing", FACINGS[Math.floorMod(facing, 4)]);
            return o;
        }
    }

    public static final String[] FACINGS = {"south", "west", "north", "east"};

    public static int facing(String s) {
        for (int i = 0; i < 4; i++) if (FACINGS[i].equalsIgnoreCase(s)) return i;
        throw new IllegalArgumentException("facing is south, west, north or east, not " + s);
    }

    /** A block of a train door and what stands there while it is closed (a block state as /setblock writes it). */
    public record Door(Pos pos, String block) {
        static Door parse(JsonElement e, String dim) {
            JsonObject o = e.getAsJsonObject();
            return new Door(Pos.parse(o, dim), o.has("block") ? o.get("block").getAsString() : "");
        }

        public JsonObject json() {
            JsonObject o = pos.json();
            o.addProperty("block", block);
            return o;
        }
    }

    /** A named spot of a station's puzzle: a button, a lever, a pressure plate, a chest, a target block. */
    public record Anchor(String id, Pos pos, JsonElement name) {
    }

    /** The lobby's cars at its platform (and extra door blocks), and the cars the rides run in (trains.json). */
    public record Trains(List<Car> lobbyCars, List<Door> lobbyDoors, List<Car> cars) {
        public static final Trains NONE = new Trains(List.of(), List.of(), List.of());

        /** The lobby's first car, or null. */
        public Car lobbyCar() {
            return lobbyCars.isEmpty() ? null : lobbyCars.get(0);
        }
    }

    /** One part of a riddle: what one player sees, and an item that player is handed for it (an item spec, or empty). */
    public record Piece(JsonElement text, String give, int count) {
    }

    /**
     * What a puzzle is: an answer in the book, two buttons within seconds, an item brought to its
     * place, plates stood on at once, or (CONDITIONS, written "all") any set of conditions in
     * the box that all have to hold at the same time, the generic kind for puzzles built with
     * redstone and blocks.
     */
    public enum Type { ANSWER, BUTTONS, ITEM, PLATES, CONDITIONS }

    /**
     * A variant a visit draws: words for the pieces ({name} in the texts and conditions), and
     * commands that set the box up for it when the group arrives and put it back when it leaves.
     */
    public record Variant(Map<String, String> vars, List<String> setup, List<String> reset, Map<String, JsonElement> texts) {
        public static final Variant NONE = new Variant(Map.of(), List.of(), List.of());

        public Variant(Map<String, String> vars, List<String> setup, List<String> reset) {
            this(vars, setup, reset, Map.of());
        }
    }

    /**
     * What makes a riddle easier to play: goal, the one line that says what to do (shown in the
     * corner of the screen); progress, whether the corner counts the conditions that hold ("2 von
     * 4"); deposit, blocks (from the origin) that take a wanted item by a right click with it in
     * hand and put it into the container the conditions look into, so no screen has to be opened;
     * gifts, the presents the players pack and the people they are for; dig, the item that digs
     * for what a condition "dug" looks for.
     */
    public record Extra(JsonElement goal, boolean progress, List<JsonArray> deposit, Gifts gifts, String dig) {
        public static final Extra NONE = new Extra(null, false, List.of(), null, "");
    }

    /** places: the presents (from the origin); names: per person all that counts as their name; shown: the name the texts use, per language. */
    public record Gifts(List<JsonArray> places, Map<String, List<String>> names, Map<String, JsonElement> shown) {
    }

    /**
     * A riddle of a station: one piece per role, what counts as the answer, a hint and the
     * solution, and for the puzzles in the box which anchors play a part. code is the number of
     * digits of a code made anew for every visit ({code} in the texts and answers).
     */
    public record Riddle(Type type, List<Piece> pieces, List<String> answers, JsonElement hint, JsonElement solution, int code, int window,
            List<String> buttons, String item, List<String> hide, String target, List<String> plates, int count, List<Variant> variants,
            List<String> setup, List<String> reset, List<JsonObject> conditions, int hold, List<JsonElement> hints, List<String> onSolve, Extra extra) {
        /** A riddle answered in the book, as before the trains. */
        public Riddle(List<Piece> pieces, List<String> answers, JsonElement hint, JsonElement solution) {
            this(Type.ANSWER, pieces, answers, hint, solution, 0, 5, List.of(), "", List.of(), "", List.of(), 0);
        }

        /** A riddle without variants, commands or conditions. */
        public Riddle(Type type, List<Piece> pieces, List<String> answers, JsonElement hint, JsonElement solution, int code, int window,
                List<String> buttons, String item, List<String> hide, String target, List<String> plates, int count) {
            this(type, pieces, answers, hint, solution, code, window, buttons, item, hide, target, plates, count, List.of(), List.of(), List.of(), List.of(), 0,
                    hint == null ? List.of() : List.of(hint), List.of(), Extra.NONE);
        }

        /** Whether the answer is right, with {code} standing for this visit's code. */
        public boolean accepts(String answer, String code) {
            String a = normalize(answer);
            if (a.isEmpty()) return false;
            for (String ok : answers) if (normalize(ok.replace("{code}", code == null ? "" : code)).equals(a)) return true;
            return false;
        }

        public boolean accepts(String answer) {
            return accepts(answer, "");
        }
    }

    /**
     * A station: a box of its own somewhere in the void. pos is its exit point (where a player
     * stands when no car brings them, and from where the box counts), origin the block its
     * puzzle's commands and conditions count from (~ ~ ~), box the half size of the
     * box, car the car its train stops in, doors the blocks of that car's door, anchors the
     * named spots of its puzzles, and its riddles. The car's doors are where the car shape has
     * them; doors adds blocks of a door of its own (a gate of the box), opened with the entry.
     */
    public record Station(String id, JsonElement name, Pos pos, Pos origin, double box, Car car, List<Door> doors, Map<String, Anchor> anchors, List<Riddle> riddles,
            Meta meta) {
        /** A station with a riddle answered in the book and nothing else (tests). */
        public Station(String id, JsonElement name, Pos pos, List<Riddle> riddles) {
            this(id, name, pos, pos, 18, null, List.of(), Map.of(), riddles, Meta.NONE);
        }

        public Station(String id, JsonElement name, Pos pos, double box, Car car, List<Door> doors, Map<String, Anchor> anchors, List<Riddle> riddles) {
            this(id, name, pos, pos, box, car, doors, anchors, riddles, Meta.NONE);
        }

        public Anchor anchor(String id) {
            return anchors.get(id);
        }

        /** Whether a place is inside the box. */
        public boolean inBox(Pos p) {
            if (p == null || !p.dim().equals(pos.dim())) return false;
            return Math.abs(p.x() - pos.x()) <= box && Math.abs(p.z() - pos.z()) <= box && p.y() > pos.y() - box && p.y() < pos.y() + box;
        }
    }

    /** Where a role steps out in a box split in halves: a place from the station's origin and the way to look. */
    public record Spawn(double x, double y, double z, float yaw) {
    }

    /**
     * What the order of the stations goes by, and what a station wants beside its puzzle:
     * family (talk, look, move, ear, try), difficulty (1 to 5) and minutes for the pairing's
     * preferences; spawns per role ("A", "B", "C"; a third without one goes with A); items
     * taken from the players when they leave the box; the times of the two hints and of the
     * solution where they differ from event.json (-1: as there); area: the boxes, from the
     * origin, the players may walk in (none: everywhere).
     */
    public record Meta(String family, int difficulty, int minutes, Map<String, Spawn> spawns, List<String> takeBack, int hint1After, int hint2After,
            int solutionAfter, String build, List<double[]> area) {
        public static final Meta NONE = new Meta("", 2, 5, Map.of(), List.of(), -1, -1, -1, "", List.of());

        public Meta(String family, int difficulty, int minutes, Map<String, Spawn> spawns, List<String> takeBack, int hint1After, int hint2After, int solutionAfter) {
            this(family, difficulty, minutes, spawns, takeBack, hint1After, hint2After, solutionAfter, "", List.of());
        }
    }

    /** The place where every trail ends (in the lobby). pieces are the words the players carry, one each, in order; chest is where the engine puts the treasure chest when the finale begins. */
    public record Treasure(Pos pos, double radius, List<JsonElement> pieces, JsonElement opened, List<String> onOpen, String reward, Pos chest, JsonElement where) {
        public static final Treasure NONE = new Treasure(null, 8, List.of(), null, List.of(), "", null, null);

        public Treasure(Pos pos, double radius, List<JsonElement> pieces, JsonElement opened, List<String> onOpen, String reward) {
            this(pos, radius, pieces, opened, onOpen, reward, null, null);
        }

        public Treasure(Pos pos, double radius, List<JsonElement> pieces, JsonElement opened, List<String> onOpen, String reward, Pos chest) {
            this(pos, radius, pieces, opened, onOpen, reward, chest, null);
        }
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

    /** Reads the folder alone. */
    public static EventData read(Path root) {
        return read(root, Map.of());
    }

    /**
     * Reads the folder (event.json, stations/*.json, trains.json, treasure.json) merged with the
     * same files from datapacks (pack: path below kronwerke_event/ to its text, e.g.
     * "stations/brunnen.json"): a file in the folder wins over the pack's of the same name. The
     * folder's event.json is what makes a server run the hunt, so without the folder there is no
     * data, whatever the packs carry.
     */
    public static EventData read(Path root, Map<String, String> pack) {
        if (!Files.isDirectory(root)) return EMPTY;
        List<String> problems = new ArrayList<>();
        Rules rules = Rules.DEFAULT;
        JsonObject ev = object(root, "event.json", pack, problems);
        if (ev != null) {
            try {
                rules = Rules.parse(ev);
            } catch (RuntimeException e) {
                problems.add("event.json: " + e.getMessage());
            }
        }
        String dim = rules.lobby() != null ? rules.lobby().dim() : DEFAULT_DIM;
        List<Station> stations = new ArrayList<>();
        Path dir = root.resolve("stations");
        java.util.TreeSet<String> names = new java.util.TreeSet<>();
        if (Files.isDirectory(dir)) {
            try (Stream<Path> list = Files.list(dir)) {
                list.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json")).forEach(names::add);
            } catch (Exception e) {
                problems.add("cannot list " + dir + ": " + e);
            }
        }
        for (String k : pack.keySet()) if (k.startsWith("stations/") && k.endsWith(".json") && k.indexOf('/', 9) < 0) names.add(k.substring(9));
        for (String n : names) {
            JsonObject o = object(root, "stations/" + n, pack, problems);
            if (o == null) continue;
            // a spare: written down, not played
            if (o.has("enabled") && !o.get("enabled").getAsBoolean()) continue;
            String id = n.substring(0, n.length() - 5);
            try {
                if (draft(o)) o = draft(id, o, dim, rules.car());
                Station st = station(id, o, dim, problems);
                stations.add(st);
                problems.addAll(Proof.check(st));
            } catch (RuntimeException e) {
                problems.add("stations/" + n + " is left out: " + e.getMessage());
            }
        }
        Trains trains = Trains.NONE;
        JsonObject tr = object(root, "trains.json", pack, problems);
        if (tr != null) {
            try {
                trains = trains(tr, dim, problems);
            } catch (RuntimeException e) {
                problems.add("trains.json is left out: " + e.getMessage());
            }
        }
        if (trains.cars().isEmpty()) problems.add("no travel car is registered (/kw event car add): players ride standing in the car they boarded");
        if (trains.lobbyCars().isEmpty()) problems.add("the lobby has no car (/kw event lobby car): players are taken from wherever they stand at the start");
        Treasure treasure = Treasure.NONE;
        JsonObject t = object(root, "treasure.json", pack, problems);
        if (t != null) {
            try {
                treasure = new Treasure(Pos.parse(t.get("pos"), dim), t.has("radius") ? t.get("radius").getAsDouble() : 8, texts(t.get("pieces")), t.get("opened"),
                        strings(t.get("on_open")), t.has("reward") ? t.get("reward").getAsString() : "", t.has("chest") ? Pos.parse(t.get("chest"), dim) : null, t.get("where"));
            } catch (RuntimeException e) {
                problems.add("treasure.json is left out: " + e.getMessage());
            }
        } else {
            problems.add("treasure.json is missing: there is no finale");
        }
        Lobby lobby = Lobby.NONE;
        JsonObject lo = object(root, "lobby.json", pack, problems);
        if (lo != null) {
            try {
                lobby = Lobby.parse(lo, dim);
            } catch (RuntimeException e) {
                problems.add("lobby.json is left out: " + e.getMessage());
            }
        }
        return new EventData(rules, List.copyOf(stations), trains, treasure, List.copyOf(problems), lobby);
    }

    static Trains trains(JsonObject o, String dim, List<String> problems) {
        List<Car> lobby = new ArrayList<>();
        if (o.has("lobby_car")) lobby.add(Car.parse(o.get("lobby_car"), dim));
        if (o.get("lobby_cars") instanceof JsonArray lc) lc.forEach(e -> lobby.add(Car.parse(e, dim)));
        List<Door> doors = new ArrayList<>();
        if (o.get("lobby_doors") instanceof JsonArray a) a.forEach(e -> doors.add(Door.parse(e, dim)));
        List<Car> cars = new ArrayList<>();
        if (o.get("cars") instanceof JsonArray a) {
            for (int i = 0; i < a.size(); i++) {
                try {
                    cars.add(Car.parse(a.get(i), dim));
                } catch (RuntimeException e) {
                    problems.add("trains.json: car " + (i + 1) + " is left out: " + e.getMessage());
                }
            }
        }
        // cars too close together hear each other and see each other's scenery
        for (int i = 0; i < cars.size(); i++) {
            for (int j = i + 1; j < cars.size(); j++) {
                if (cars.get(i).anchor().distance(cars.get(j).anchor()) < 100) problems.add("travel cars " + (i + 1) + " and " + (j + 1) + " are less than 100 blocks apart");
            }
        }
        return new Trains(List.copyOf(lobby), List.copyOf(doors), List.copyOf(cars));
    }

    static Station station(String id, JsonObject o, String dim, List<String> problems) {
        if (!id.matches("[a-z0-9_]+")) throw new IllegalArgumentException("a station's name has small letters, digits and _ only");
        Pos pos = Pos.parse(o.get("pos"), dim);
        Map<String, Anchor> anchors = new LinkedHashMap<>();
        if (o.get("anchors") instanceof JsonObject as) {
            for (var e : as.entrySet()) {
                JsonObject a = e.getValue().getAsJsonObject();
                anchors.put(e.getKey(), new Anchor(e.getKey(), Pos.parse(a.get("pos"), pos.dim()), a.has("name") ? a.get("name") : new JsonPrimitive(e.getKey())));
            }
        }
        List<Riddle> riddles = new ArrayList<>();
        if (o.get("riddles") instanceof JsonArray a) {
            for (int i = 0; i < a.size(); i++) {
                String where = "station " + id + ", riddle " + (i + 1);
                try {
                    Riddle r = riddle(a.get(i).getAsJsonObject(), anchors, where, problems);
                    if (r != null) riddles.add(r);
                } catch (RuntimeException e) {
                    problems.add(where + " is left out: " + e.getMessage());
                }
            }
        }
        if (riddles.isEmpty()) throw new IllegalArgumentException("no riddles");
        Car car = o.has("car") ? Car.parse(o.get("car"), pos.dim()) : null;
        if (car == null) problems.add("station " + id + " has no car (/kw event station car " + id + "): players are put at its exit point");
        List<Door> doors = new ArrayList<>();
        if (o.get("doors") instanceof JsonArray d) d.forEach(e -> doors.add(Door.parse(e, pos.dim())));
        double box = o.has("box") ? Math.max(4, o.get("box").getAsDouble()) : 18;
        Pos origin = o.has("origin") ? Pos.parse(o.get("origin"), pos.dim()) : new Pos(pos.dim(), Math.floor(pos.x()), Math.floor(pos.y()), Math.floor(pos.z()));
        Map<String, Spawn> spawns = new LinkedHashMap<>();
        if (o.get("spawns") instanceof JsonObject sp) {
            for (var e : sp.entrySet()) {
                JsonArray a = e.getValue().getAsJsonArray();
                spawns.put(e.getKey().toUpperCase(Locale.ROOT), new Spawn(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble(), a.size() > 3 ? a.get(3).getAsFloat() : 0f));
            }
        }
        Meta meta = new Meta(o.has("family") ? o.get("family").getAsString().toLowerCase(Locale.ROOT) : "", o.has("difficulty") ? o.get("difficulty").getAsInt() : 2,
                o.has("minutes") ? o.get("minutes").getAsInt() : 5, Map.copyOf(spawns), strings(o.get("take_back")), o.has("hint1_after") ? o.get("hint1_after").getAsInt() : -1,
                o.has("hint2_after") ? o.get("hint2_after").getAsInt() : -1, o.has("solution_after") ? o.get("solution_after").getAsInt() : -1,
                o.has("build") ? o.get("build").getAsString() : "", boxes(o.get("area")));
        return new Station(id, o.has("name") ? o.get("name") : new JsonPrimitive(id), pos, origin, box, car, List.copyOf(doors), Map.copyOf(anchors), List.copyOf(riddles), meta);
    }

    /** Whether a station is written in the puzzle drafts' form (positions from the box's corner, solve, pieces per role). */
    static boolean draft(JsonObject o) {
        return o.has("solve") && o.get("pieces") instanceof JsonObject;
    }

    /**
     * A station in the puzzle drafts' form turned into this engine's: every position counts from
     * the box's north west corner at ground level (origin_abs, or box.origin, in box.dim), the car
     * is car.nbt placed at car.origin with car.rotation, spawns and the solve conditions are
     * blocks of the box, setup is a macro function called with a variant's args, reset and
     * on_solve run from the corner, and pieces, hints and solution are texts per role.
     */
    static JsonObject draft(String id, JsonObject d, String dim, CarShape shape) {
        JsonObject box = d.get("box") instanceof JsonObject b ? b : new JsonObject();
        String sdim = box.has("dim") ? box.get("dim").getAsString() : dim;
        JsonArray oa = d.has("origin_abs") ? d.getAsJsonArray("origin_abs") : box.getAsJsonArray("origin");
        if (oa == null) throw new IllegalArgumentException("the draft has no origin_abs");
        double ox = oa.get(0).getAsDouble(), oy = oa.get(1).getAsDouble(), oz = oa.get(2).getAsDouble();
        JsonArray size = d.get("size") instanceof JsonArray a ? a : null;
        double sx = size != null ? size.get(0).getAsDouble() : 32, sz = size != null ? size.get(2).getAsDouble() : 32;
        JsonObject out = new JsonObject();
        out.add("name", d.has("title") ? d.get("title") : new JsonPrimitive(id));
        for (String k : new String[] {"family", "difficulty", "minutes", "hint1_after", "hint2_after", "solution_after", "build", "enabled"}) if (d.has(k)) out.add(k, d.get(k));
        out.add("origin", new Pos(sdim, ox, oy, oz).json());
        out.add("pos", new Pos(sdim, ox + sx / 2, oy + 1, oz + sz / 2).json());
        out.addProperty("box", Math.max(sx, sz) / 2);
        if (d.get("car") instanceof JsonObject c && c.get("origin") instanceof JsonArray co) {
            // car.nbt unrotated: its length along x, the doors on its north wall, the front east
            double ax = shape.halfLength() + 1, az = shape.halfWidth() + 1;
            int turns = switch (c.has("rotation") ? c.get("rotation").getAsString().toLowerCase(Locale.ROOT) : "none") {
                case "none" -> 0;
                case "clockwise_90" -> 1;
                case "clockwise_180", "180" -> 2;
                case "counterclockwise_90" -> 3;
                default -> throw new IllegalArgumentException("car.rotation is none, clockwise_90, clockwise_180 or counterclockwise_90");
            };
            for (int i = 0; i < turns; i++) {
                double t = ax;
                ax = -az;
                az = t;
            }
            JsonObject car = new Pos(sdim, ox + co.get(0).getAsDouble() + ax, oy + co.get(1).getAsDouble(), oz + co.get(2).getAsDouble() + az).json();
            car.addProperty("facing", FACINGS[(3 + turns) % 4]);
            out.add("car", car);
        }
        if (d.get("spawns") instanceof JsonObject sp) {
            JsonObject spawns = new JsonObject();
            for (var e : sp.entrySet()) {
                JsonArray a = e.getValue().getAsJsonArray();
                double x = a.get(0).getAsDouble(), z = a.get(2).getAsDouble(), dx = sx / 2 - x, dz = sz / 2 - z;
                // looking into the box, along the longer way to its middle
                float yaw = a.size() > 3 ? a.get(3).getAsFloat() : Math.abs(dz) >= Math.abs(dx) ? (dz > 0 ? 0 : 180) : (dx > 0 ? -90 : 90);
                JsonArray s = new JsonArray();
                s.add(x + 0.5);
                s.add(a.get(1).getAsDouble());
                s.add(z + 0.5);
                s.add(yaw);
                spawns.add(e.getKey(), s);
            }
            out.add("spawns", spawns);
        }
        if (d.has("cleanup_items")) out.add("take_back", d.get("cleanup_items"));
        JsonObject solve = d.getAsJsonObject("solve");
        JsonObject r = new JsonObject();
        JsonArray answers = new JsonArray(), conditions = new JsonArray();
        if (solve.get("conditions") instanceof JsonArray cs) {
            for (JsonElement ce : cs) {
                JsonObject c = ce.getAsJsonObject();
                String type = c.has("type") ? c.get("type").getAsString() : "";
                JsonObject n = new JsonObject();
                switch (type) {
                    case "answer" -> {
                        strings(c.get("answers")).forEach(answers::add);
                        continue;
                    }
                    case "block_state" -> {
                        n.add("block", c.get("pos"));
                        if (c.has("block")) n.add("is", c.get("block"));
                        if (c.has("properties")) n.add("state", c.get("properties"));
                    }
                    case "players_in" -> {
                        List<String> roles = strings(c.get("roles"));
                        n.addProperty("player", roles.isEmpty() ? "any" : String.join("|", roles));
                        n.add("area", c.get("area"));
                    }
                    case "container" -> {
                        n.add("container", c.get("pos"));
                        n.add("item", c.get("item"));
                        if (c.has("count")) n.add("count", c.get("count"));
                    }
                    case "item_in" -> {
                        n.add("entity_item", c.get("item"));
                        n.add("area", c.get("area"));
                        if (c.has("count")) n.add("count", c.get("count"));
                    }
                    case "signal" -> {
                        n.add("signal", c.get("pos"));
                        if (c.has("min")) n.add("min", c.get("min"));
                    }
                    default -> throw new IllegalArgumentException("a condition of type " + type + " is not known");
                }
                conditions.add(n);
            }
        }
        if (!answers.isEmpty() && !conditions.isEmpty()) throw new IllegalArgumentException("a draft mixes answer with conditions in the box");
        r.addProperty("type", answers.isEmpty() ? "all" : "answer");
        if (!answers.isEmpty()) r.add("answers", answers);
        else r.add("conditions", conditions);
        if (solve.has("hold_ticks")) r.add("hold", solve.get("hold_ticks"));
        JsonArray pieces = new JsonArray();
        JsonObject ps = d.getAsJsonObject("pieces");
        for (String role : new String[] {"A", "B", "C"}) if (ps.has(role)) pieces.add(ps.get(role));
        r.add("pieces", pieces);
        if (d.has("hints")) r.add("hints", d.get("hints"));
        if (d.has("solution")) r.add("solution", d.get("solution"));
        String setup = d.has("setup") && d.get("setup").isJsonPrimitive() ? d.get("setup").getAsString() : "";
        if (d.get("variants") instanceof JsonArray vs && !vs.isEmpty()) {
            JsonArray variants = new JsonArray();
            for (JsonElement ve : vs) {
                JsonObject v = ve.getAsJsonObject(), args = v.get("args") instanceof JsonObject ao ? ao : new JsonObject(), vars = new JsonObject();
                for (var e : args.entrySet()) vars.addProperty(e.getKey(), e.getValue().isJsonPrimitive() ? e.getValue().getAsString() : e.getValue().toString());
                JsonObject nv = new JsonObject();
                nv.add("vars", vars);
                if (v.get("text") instanceof JsonObject tx) nv.add("texts", tx);
                if (!setup.isEmpty()) nv.addProperty("setup", "function " + setup + " " + snbt(args));
                variants.add(nv);
            }
            r.add("variants", variants);
        } else if (!setup.isEmpty()) {
            r.addProperty("setup", "function " + setup);
        }
        if (d.has("reset") && d.get("reset").isJsonPrimitive()) r.addProperty("reset", "function " + d.get("reset").getAsString());
        if (d.has("on_solve")) r.add("on_solve", d.get("on_solve"));
        JsonArray riddles = new JsonArray();
        riddles.add(r);
        out.add("riddles", riddles);
        return out;
    }

    /** A compound as a function macro takes it: keys and texts in double quotes, numbers and truth values bare. */
    static String snbt(JsonElement e) {
        if (e instanceof JsonObject o) {
            StringBuilder b = new StringBuilder("{");
            for (var en : o.entrySet()) {
                if (b.length() > 1) b.append(',');
                b.append(quote(en.getKey())).append(':').append(snbt(en.getValue()));
            }
            return b.append('}').toString();
        }
        if (e instanceof JsonArray a) {
            StringBuilder b = new StringBuilder("[");
            for (int i = 0; i < a.size(); i++) b.append(i > 0 ? "," : "").append(snbt(a.get(i)));
            return b.append(']').toString();
        }
        if (e instanceof JsonPrimitive p && (p.isNumber() || p.isBoolean())) return p.getAsString();
        return quote(e == null || e.isJsonNull() ? "" : e.getAsString());
    }

    private static String quote(String s) {
        return '"' + s.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    /** One riddle; null (and a problem named) where it cannot be played. */
    static Riddle riddle(JsonObject r, Map<String, Anchor> anchors, String where, List<String> problems) {
        String typeName = r.has("type") ? r.get("type").getAsString().toUpperCase(Locale.ROOT) : "ANSWER";
        Type type = typeName.equals("ALL") ? Type.CONDITIONS : Type.valueOf(typeName);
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
        if (pieces.size() < 2) problems.add(where + ": a riddle needs a piece for each of two players");
        List<String> answers = strings(r.get("answers"));
        int code = r.has("code") ? Math.max(0, Math.min(9, r.get("code").getAsInt())) : 0;
        int window = r.has("window") ? Math.max(1, Math.min(60, r.get("window").getAsInt())) : 5;
        List<String> buttons = strings(r.get("buttons")), hide = strings(r.get("hide")), plates = strings(r.get("plates"));
        String item = r.has("item") ? r.get("item").getAsString() : "", target = r.has("target") ? r.get("target").getAsString() : "";
        int count = r.has("count") ? Math.max(1, r.get("count").getAsInt()) : 0;
        List<Variant> variants = new ArrayList<>();
        if (r.get("variants") instanceof JsonArray vs) {
            for (JsonElement ve : vs) {
                JsonObject v = ve.getAsJsonObject();
                Map<String, String> vars = new LinkedHashMap<>();
                if (v.get("vars") instanceof JsonObject vo) vo.entrySet().forEach(e -> vars.put(e.getKey(), e.getValue().getAsString()));
                // texts: words in the player's language ({"de": ..., "en": ...}) for the pieces, hints and solution
                Map<String, JsonElement> texts = new LinkedHashMap<>();
                if (v.get("texts") instanceof JsonObject to) to.entrySet().forEach(e -> texts.put(e.getKey(), e.getValue()));
                variants.add(new Variant(Map.copyOf(vars), strings(v.get("setup")), strings(v.get("reset")), Map.copyOf(texts)));
            }
        }
        List<JsonObject> conditions = new ArrayList<>();
        if (r.get("conditions") instanceof JsonArray cs) for (JsonElement c : cs) conditions.add(c.getAsJsonObject());
        int hold = r.has("hold") ? Math.max(0, r.get("hold").getAsInt()) : 0;
        List<String> needed = new ArrayList<>();
        switch (type) {
            case CONDITIONS -> {
                if (conditions.isEmpty()) throw new IllegalArgumentException("a riddle of conditions needs \"conditions\"");
                for (JsonObject c : conditions) {
                    if (!(c.has("block") || c.has("signal") || c.has("container") || c.has("player") || c.has("entity_item") || c.has("gift") || c.has("dug"))) {
                        throw new IllegalArgumentException("a condition is block, signal, container, player, entity_item, gift or dug: " + c);
                    }
                    if (c.has("gift") && !(r.get("gifts") instanceof JsonObject)) throw new IllegalArgumentException("a condition \"gift\" needs \"gifts\": {\"places\": [...], \"names\": {...}}");
                }
            }
            case ANSWER -> {
                if (answers.isEmpty()) problems.add(where + " has no answer: only the solution after the time ends it");
            }
            case BUTTONS -> {
                if (buttons.size() < 2) throw new IllegalArgumentException("a button riddle needs at least two buttons (\"buttons\": [anchor names])");
                needed.addAll(buttons);
            }
            case ITEM -> {
                if (item.isEmpty() || target.isEmpty() || hide.isEmpty()) throw new IllegalArgumentException("an item riddle needs \"item\", \"hide\" (anchor names) and \"target\"");
                needed.addAll(hide);
                needed.add(target);
            }
            case PLATES -> {
                if (plates.isEmpty()) throw new IllegalArgumentException("a plate riddle needs \"plates\" (anchor names)");
                needed.addAll(plates);
                if (count > plates.size()) throw new IllegalArgumentException("count is more than there are plates");
            }
        }
        for (String n : needed) if (!anchors.containsKey(n)) throw new IllegalArgumentException("the anchor " + n + " is not there (/kw event station anchor)");
        List<JsonArray> deposit = new ArrayList<>();
        if (r.get("deposit") instanceof JsonArray ds) for (JsonElement d : ds) deposit.add(d.getAsJsonArray());
        Gifts gifts = null;
        if (r.get("gifts") instanceof JsonObject go) {
            List<JsonArray> places = new ArrayList<>();
            go.getAsJsonArray("places").forEach(p -> places.add(p.getAsJsonArray()));
            Map<String, List<String>> names = new LinkedHashMap<>();
            Map<String, JsonElement> shown = new LinkedHashMap<>();
            for (var e : go.getAsJsonObject("names").entrySet()) {
                names.put(e.getKey(), strings(e.getValue().getAsJsonObject().get("also")));
                shown.put(e.getKey(), e.getValue());
            }
            gifts = new Gifts(List.copyOf(places), names, shown);
        }
        List<JsonElement> hints = r.has("hints") ? texts(r.get("hints")) : texts(r.get("hint"));
        return new Riddle(type, List.copyOf(pieces), answers, hints.isEmpty() ? null : hints.get(0), r.get("solution"), code, window, buttons, item, hide, target, plates,
                count, List.copyOf(variants), strings(r.get("setup")), strings(r.get("reset")), List.copyOf(conditions), hold, hints, strings(r.get("on_solve")),
                new Extra(r.get("goal"), r.has("progress") && r.get("progress").getAsBoolean(), List.copyOf(deposit), gifts, r.has("dig") ? r.get("dig").getAsString() : ""));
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

    /** A file of the event: the folder's, else the datapacks'. */
    private static JsonObject object(Path root, String name, Map<String, String> pack, List<String> problems) {
        Path file = root.resolve(name);
        if (Files.isRegularFile(file)) return object(file, problems);
        String text = pack.get(name);
        if (text == null) return null;
        try {
            return JsonParser.parseString(text).getAsJsonObject();
        } catch (Exception e) {
            problems.add(name + " (datapack) does not read: " + e.getMessage());
            return null;
        }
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
