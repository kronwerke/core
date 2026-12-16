package de.kronwerke.core.event;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.context.CommandContext;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.EventData.Car;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Hunt.Runner;
import de.kronwerke.core.event.logic.Puzzle;
import de.kronwerke.core.event.logic.Walk;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * The evening played by the server itself (/kw event test run): for every station a pair of
 * players without a game (event/EventPlay) who do everything on their own feet and with their
 * own hands. They walk from the lobby into the train, ride, step out, do at the station what
 * its walkthrough says (look for a place from which the thing can be reached and seen, walk
 * there, click), and walk back into the train. Nothing is set for them: a wall in the way, a
 * lever out of reach, a door without collision or a win that is not noticed shows as it would
 * for a player.
 *
 * A walkthrough is a file kronwerke_event/walk/&lt;station&gt;.json of a datapack:
 * {"steps": [...], "variants": [[...], ...]}, the steps of the visit's variant after the
 * common ones; {name} is a word of the variant. A step is "who what where", positions from the
 * station's origin: "A use 13 5 9", "A use 13 5 9 3" (three times), "B hold 15 2 7 4" (the
 * button kept down for seconds, while the next step runs), "A walk 4 1 11", "A to 7 1 8"
 * (straight, over what nobody sees), "B item minecraft:snowball" (into the hand), "B throw 22 7
 * 4 until 13 8 14" (until that block changes), "B take 1 16", "B put 1 2 3" (slot, count, into),
 * "B close", "B frame 19 4 7 6", "A mount 7 1 26", "A jump", "B answer {word}", "wait 2".
 * Without a file the steps follow from the puzzle: its answer typed, its levers flipped, its
 * places walked to.
 */
public final class EventTour {
    private enum Phase { JOIN, BOARD, RIDE, OUT, SOLVE, SOLVED, BACK }

    private static final class Session {
        final String id;
        final int variant;
        final EventPlay.Bot[] bots = new EventPlay.Bot[2];
        /** The bots by their role at the station: A, B. */
        EventPlay.Bot[] role;
        Phase phase = Phase.JOIN;
        int since, began, aboard;
        final boolean[] own = new boolean[2];
        List<String> steps = List.of();
        int at, stage, tries, wait, count, drawn;
        BlockPos spot;
        BlockState watched;
        int solvedBefore;
        final List<String> found = new ArrayList<>();

        Session(String id, int variant) {
            this.id = id;
            this.variant = variant;
        }

        String name() {
            return id + (variant >= 0 ? "/" + (variant + 1) : "");
        }
    }

    private static final Deque<Session> todo = new ArrayDeque<>();
    private static final List<Session> now = new ArrayList<>();
    private static final Map<String, String> done = new LinkedHashMap<>();
    private static int good, bad, names;
    /** Where the players stood at a station, from its origin: what the area of a station has to hold. */
    private static final Map<String, java.util.Set<BlockPos>> trails = new LinkedHashMap<>();
    private static boolean running;
    private static CommandSourceStack asked;

    private EventTour() {
    }

    static boolean running() {
        return running;
    }

    static void clear() {
        todo.clear();
        now.clear();
        running = false;
        Puzzle.NAMED.clear();
        Hunt h = EventMode.hunt();
        if (h != null) h.manual = false;
    }

    // ---- the command ----

    static int run(CommandContext<CommandSourceStack> c, String which, String variant) {
        CommandSourceStack s = c.getSource();
        if (!EventMode.on()) return fail(s, "Keine Jagd auf diesem Server.");
        if (which.equals("result")) return result(s);
        if (which.equals("stop")) {
            if (!running) return fail(s, "Es läuft kein Testlauf.");
            finish("abgebrochen");
            return 1;
        }
        if (EventTry.on()) return fail(s, "Es wird gerade eine Station ausprobiert. Beenden: /kw event try stop");
        if (running) return fail(s, "Es läuft schon ein Testlauf (" + done.size() + " fertig, " + (todo.size() + now.size()) + " stehen aus).");
        Hunt h = EventMode.hunt();
        for (Runner r : h.runners()) {
            ServerPlayer p = r.online() ? s.getServer().getPlayerList().getPlayer(java.util.UUID.fromString(r.id)) : null;
            if (p != null && !(p instanceof de.kronwerke.core.loadtest.LoadBot)) return fail(s, "Nicht, solange jemand mitspielt (" + r.name + ").");
        }
        done.clear();
        trails.clear();
        EventFence.clear();
        good = bad = 0;
        for (EventData.Station st : h.data().stations()) {
            if (!which.equals("all") && !Arrays.asList(which.split("\\+")).contains(st.id())) continue;
            int n = st.riddles().isEmpty() ? 0 : st.riddles().get(0).variants().size();
            if (variant.equals("every")) for (int v = 0; v < n; v++) todo.add(new Session(st.id(), v));
            else if (variant.isEmpty()) todo.add(new Session(st.id(), -1));
            else if (variant.matches("[0-9]+") && Integer.parseInt(variant) >= 1 && Integer.parseInt(variant) <= n) todo.add(new Session(st.id(), Integer.parseInt(variant) - 1));
        }
        if (todo.isEmpty()) return fail(s, "Diese Station oder Variante gibt es nicht.");
        // the same station not twice in a row, so its box has time to be put back
        List<Session> all = new ArrayList<>(todo);
        all.sort(java.util.Comparator.comparingInt(x -> x.variant));
        todo.clear();
        todo.addAll(all);
        EventMode.reset();
        running = true;
        EventMode.begin();
        h.manual = true;
        asked = s;
        s.sendSuccess(() -> Component.literal("Testlauf: " + todo.size() + " Besuche, immer ein Paar zu Fuß und mit der Maus. Das Ergebnis kommt von selbst, zwischendurch mit /kw event test run result."), false);
        return 1;
    }

    private static int result(CommandSourceStack s) {
        if (done.isEmpty() && !running) return fail(s, "Noch kein Testlauf: /kw event test run all");
        StringBuilder b = new StringBuilder(running ? "Läuft noch: " + now.size() + " unterwegs, " + todo.size() + " warten." : "Fertig.");
        for (Session x : now) b.append("\n  unterwegs: ").append(x.name()).append(" (").append(x.phase.name().toLowerCase(Locale.ROOT)).append(x.phase == Phase.SOLVE && x.at < x.steps.size() ? ", " + x.steps.get(x.at) : "").append(')');
        for (var e : done.entrySet()) b.append('\n').append(e.getKey()).append(": ").append(e.getValue());
        b.append("\n").append(good).append(" in Ordnung, ").append(bad).append(" mit Befund.");
        s.sendSuccess(() -> Component.literal(b.toString()), false);
        return 1;
    }

    private static int fail(CommandSourceStack s, String why) {
        s.sendFailure(Component.literal(why));
        return 0;
    }

    // ---- every tick ----

    static void tick(MinecraftServer server) {
        if (!running) return;
        Hunt h = EventMode.hunt();
        if (h == null || h.phase() != Hunt.Phase.SPREAD) {
            finish("die Jagd läuft nicht mehr");
            return;
        }
        int t = server.getTickCount();
        int most = Math.max(1, Math.min(6, h.data().trains().cars().size() / 2));
        if (t % 20 == 0 && now.size() < most) {
            for (Session s : todo) {
                if (now.stream().anyMatch(x -> x.id.equals(s.id))) continue;
                todo.remove(s);
                now.add(s);
                s.since = s.began = t;
                break;
            }
        }
        for (Session s : new ArrayList<>(now)) {
            String end;
            try {
                end = step(server, h, s, t);
            } catch (RuntimeException e) {
                KronwerkeCore.LOGGER.warn("event: the test run at {} broke", s.name(), e);
                end = "Fehler im Testlauf: " + e;
            }
            if (end == null) trail(h, s);
            else close(server, s, end, t);
        }
        if (now.isEmpty() && todo.isEmpty()) finish(null);
    }

    private static void trail(Hunt h, Session s) {
        EventData.Station st = h.data().station(s.id);
        if (st == null || s.role == null || s.phase.ordinal() < Phase.OUT.ordinal()) return;
        var o = st.origin();
        for (EventPlay.Bot b : s.bots) {
            if (b.entity == null || Math.abs(b.entity.getX() - st.pos().x()) > 130 || Math.abs(b.entity.getZ() - st.pos().z()) > 130) continue;
            trails.computeIfAbsent(s.id, k -> new java.util.HashSet<>()).add(BlockPos.containing(b.entity.getX() - o.x(), b.entity.getY() - o.y(), b.entity.getZ() - o.z()));
        }
    }

    private static void close(MinecraftServer server, Session s, String end, int t) {
        now.remove(s);
        for (EventPlay.Bot b : s.bots) if (b != null && EventFence.held(b.id) > 0) s.found.add(b.name + " ist " + EventFence.held(b.id) + " mal an die Grenze gestoßen");
        if (!end.isEmpty()) s.found.add(0, end);
        boolean ok = s.found.isEmpty();
        if (ok) good++;
        else bad++;
        String line = (ok ? "in Ordnung" : String.join(" | ", s.found) + " [Variante " + (s.variant >= 0 ? s.variant + 1 : s.drawn) + "]") + " (" + (t - s.began) / 20 + " s)";
        done.put(s.name(), line);
        KronwerkeCore.LOGGER.info("event: test run, station {}: {}", s.name(), line);
        for (EventPlay.Bot b : s.bots) if (b != null) EventPlay.remove(server, b);
    }

    private static void finish(String why) {
        MinecraftServer server = EventMode.server();
        for (Session s : new ArrayList<>(now)) close(server, s, "abgebrochen", server.getTickCount());
        clear();
        EventMode.reset();
        StringBuilder b = new StringBuilder("Testlauf" + (why == null ? " fertig: " : " " + why + ": ") + good + " Besuche in Ordnung, " + bad + " mit Befund.");
        for (var e : done.entrySet()) if (!e.getValue().startsWith("in Ordnung")) b.append("\n  ").append(e.getKey()).append(": ").append(e.getValue());
        KronwerkeCore.LOGGER.info("event: {}", b);
        try {
            List<String> all = new ArrayList<>();
            done.forEach((k, v) -> all.add(k + ": " + v));
            for (var e : trails.entrySet()) {
                List<String> csv = new ArrayList<>(List.of("x,y,z"));
                for (BlockPos q : e.getValue()) csv.add(q.getX() + "," + q.getY() + "," + q.getZ());
                Files.write(Path.of("kronwerke", "event", "trail-" + e.getKey() + ".csv"), csv, StandardCharsets.UTF_8);
            }
            Files.write(Path.of("kronwerke", "event", "test-run.txt"), all, StandardCharsets.UTF_8);
        } catch (java.io.IOException | RuntimeException e) {
            KronwerkeCore.LOGGER.warn("event: the test run's result was not written: {}", e.toString());
        }
        if (asked != null) asked.sendSuccess(() -> Component.literal(b.toString()), true);
        asked = null;
    }

    private static void to(Session s, Phase p, int t) {
        s.phase = p;
        s.since = t;
    }

    /** One tick of a visit: null while it goes on, "" when it is through, else what went wrong. */
    private static String step(MinecraftServer server, Hunt h, Session s, int t) {
        int in = t - s.since;
        EventData.CarShape shape = h.rules().car();
        EventData.Station st = h.data().station(s.id);
        if (st == null) return "die Station gibt es nicht mehr";
        if (s.phase != Phase.JOIN) {
            for (EventPlay.Bot b : s.bots) if (b.entity == null || b.entity.isRemoved()) return "ein Spieler ist verschwunden";
        }
        switch (s.phase) {
            case JOIN -> {
                if (s.bots[0] == null) {
                    for (int i = 0; i < 2; i++) {
                        s.bots[i] = EventPlay.add(server, "Probe" + (++names % 1000));
                        if (s.bots[i] == null) return "ein Testspieler konnte nicht beitreten";
                        s.bots[i].hands = true;
                    }
                    return null;
                }
                if (in < 40) return null;
                if (s.variant >= 0) Puzzle.NAMED.put(s.id, s.variant);
                String why = h.force(s.bots[0].name, s.bots[1].name, s.id, EventMode.clock());
                Puzzle.NAMED.remove(s.id);
                if (why != null) return in > 1200 ? "kein Treffen: " + why : null;
                to(s, Phase.BOARD, t);
            }
            case BOARD -> {
                boolean gone = true;
                for (int i = 0; i < 2; i++) {
                    EventPlay.Bot b = s.bots[i];
                    Runner r = h.runner(b.id.toString());
                    if (r == null) return "ein Spieler ist nicht in der Jagd";
                    if (r.ride() != null && !r.ride().boarding()) continue;
                    gone = false;
                    Car mine = EventMode.lobbyCarOf(b.entity);
                    if (mine != null) {
                        s.own[i] = true;
                        continue;
                    }
                    if (b.path == null && t % 20 == i * 10 && r.ride() != null) intoCar(b, h.data().trains().lobbyCars(), shape);
                }
                if (gone) {
                    for (int i = 0; i < 2; i++) if (!s.own[i]) s.found.add("in der Lobby nicht in den Zug gekommen");
                    to(s, Phase.RIDE, t);
                } else if (in > 20 * 260) return "der Zug fährt nicht aus der Lobby ab";
            }
            case RIDE -> {
                Runner r = h.runner(s.bots[0].id.toString());
                Hunt.Meeting m = r.meeting();
                if (m == null) return "das Treffen ist geplatzt";
                if (m.together()) {
                    s.role = new EventPlay.Bot[2];
                    for (EventPlay.Bot b : s.bots) s.role[Math.min(1, m.role(b.id.toString()))] = b;
                    if (s.role[0] == null || s.role[1] == null) return "die Rollen A und B sind nicht verteilt";
                    to(s, Phase.OUT, t);
                } else if (in > 20 * 300) return "kommt nicht an der Station an";
            }
            case OUT -> {
                // the players are set out and the box is set up within these seconds
                if (in < 120) return null;
                Runner r = h.runner(s.bots[0].id.toString());
                if (r.meeting() == null) return "das Treffen ist geplatzt";
                if (st.car() != null) {
                    for (EventPlay.Bot b : s.bots) if (EventTrains.inside(st.car(), shape, b.entity)) s.found.add(b.name + " kommt nicht aus dem Wagen");
                    int open = EventTrains.hollow(server, st.car(), shape);
                    if (open > 0) s.found.add(open + " geschlossene Wagentüren, durch die man gehen kann");
                }
                s.steps = steps(st, r.meeting().puzzle(), s);
                s.drawn = variantOf(st, r);
                s.solvedBefore = r.solved();
                to(s, Phase.SOLVE, t);
            }
            case SOLVE -> {
                Runner r = h.runner(s.bots[0].id.toString());
                if (r.solved() > s.solvedBefore) {
                    to(s, Phase.BACK, t);
                    return null;
                }
                if (in > 20 * 400) return "nach 400 s nicht gelöst, beim Schritt " + (s.at < s.steps.size() ? s.steps.get(s.at) : "Ende");
                if (s.wait > 0) {
                    s.wait--;
                    return null;
                }
                if (s.at >= s.steps.size()) {
                    to(s, Phase.SOLVED, t);
                    return null;
                }
                String why = act(server, st, s, s.steps.get(s.at));
                if (why == null) return null;
                if (!why.isEmpty()) return "Schritt \"" + s.steps.get(s.at) + "\": " + why;
                s.at++;
                s.stage = 0;
                s.tries = 0;
                s.count = 0;
                s.spot = null;
            }
            case SOLVED -> {
                Runner r = h.runner(s.bots[0].id.toString());
                if (r.solved() > s.solvedBefore) to(s, Phase.BACK, t);
                else if (in > 20 * 15) return "alle Schritte getan, aber das Spiel erkennt die Lösung nicht (Variante " + variantOf(st, r) + ")";
            }
            case BACK -> {
                if (st.car() == null) return "";
                boolean gone = true;
                for (int i = 0; i < 2; i++) {
                    EventPlay.Bot b = s.bots[i];
                    Runner r = h.runner(b.id.toString());
                    boolean inside = EventTrains.inside(st.car(), shape, b.entity);
                    if (r.ride() != null && !r.ride().boarding()) continue;
                    gone = false;
                    if (inside) {
                        s.aboard |= 1 << i;
                        continue;
                    }
                    if (b.entity.containerMenu != b.entity.inventoryMenu) EventPlay.close(b, b.entity);
                    if (b.path == null && t % 20 == i * 10) intoCar(b, List.of(st.car()), shape);
                }
                if (s.aboard == 3) return "";
                // the train leaves by itself with whoever is missing after the boarding time: before that both were in it
                if (gone && in < (h.rules().boardTimeout() - 2) * 20) return "";
                if (gone || in > 20 * 70) return "gelöst, aber nicht zurück in den Zug gekommen (" + where(s, st) + ")";
            }
        }
        return null;
    }

    private static String where(Session s, EventData.Station st) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < 2; i++) {
            if ((s.aboard & 1 << i) != 0) continue;
            ServerPlayer p = s.bots[i].entity;
            b.append(b.isEmpty() ? "" : ", ").append(s.role != null && s.role[0] == s.bots[i] ? "A" : "B").append(" bei ").append(rel(st, p));
        }
        return b.toString();
    }

    private static String rel(EventData.Station st, ServerPlayer p) {
        return (int) Math.floor(p.getX() - st.origin().x()) + " " + (int) Math.floor(p.getY() + 0.01 - st.origin().y()) + " " + (int) Math.floor(p.getZ() - st.origin().z());
    }

    private static int variantOf(EventData.Station st, Runner r) {
        return r.meeting() == null ? 0 : st.riddles().get(0).variants().indexOf(r.meeting().puzzle().variant) + 1;
    }

    /** On foot into the nearest of the cars one can walk into. */
    private static void intoCar(EventPlay.Bot b, List<Car> cars, EventData.CarShape shape) {
        List<Car> near = new ArrayList<>(cars);
        near.sort(java.util.Comparator.comparingDouble(c -> EventTrains.world(c, 0, 1, 0).distanceToSqr(b.entity.position())));
        for (Car c : near) {
            for (int along : new int[] {shape.entry(), 0, shape.exits().isEmpty() ? 0 : shape.exits().get(0)}) {
                Vec3 v = EventTrains.world(c, 0, 1, along);
                String said = EventPlay.walk(b, b.entity, v.x, v.y, v.z);
                if (b.path != null) return;
                if (said.startsWith("Zu weit")) {
                    // closer first
                    Vec3 d = v.subtract(b.entity.position());
                    Vec3 half = b.entity.position().add(d.scale(30 / d.length()));
                    EventPlay.walk(b, b.entity, half.x, Double.NaN, half.z);
                    if (b.path != null) return;
                }
            }
        }
    }

    // ---- the steps ----

    private static List<String> steps(EventData.Station st, Puzzle z, Session s) {
        List<String> out = new ArrayList<>();
        String text = EventMode.eventFile("walk/" + st.id() + ".json");
        if (text != null) {
            JsonObject o = JsonParser.parseString(text).getAsJsonObject();
            if (o.get("steps") instanceof JsonArray a) a.forEach(e -> out.add(z.fill(e.getAsString())));
            int v = st.riddles().get(0).variants().indexOf(z.variant);
            if (v >= 0 && o.get("variants") instanceof JsonArray a && v < a.size()) a.get(v).getAsJsonArray().forEach(e -> out.add(z.fill(e.getAsString())));
            if (o.get("after") instanceof JsonArray a) a.forEach(e -> out.add(z.fill(e.getAsString())));
            return out;
        }
        // no walkthrough: what the puzzle itself asks for
        ServerLevel level = EventTrains.level(EventMode.server(), st.origin().dim());
        for (JsonObject raw : z.riddle.conditions()) {
            JsonObject c = JsonParser.parseString(z.fill(raw.toString())).getAsJsonObject();
            if (c.has("block") && c.get("is").getAsString().endsWith("lever") && level != null) {
                int[] p = ints(c.getAsJsonArray("block"));
                boolean want = c.getAsJsonObject("state").get("powered").getAsString().equals("true");
                BlockState b = level.getBlockState(at(st, p[0], p[1], p[2]));
                if (b.hasProperty(BlockStateProperties.POWERED) && b.getValue(BlockStateProperties.POWERED) != want) out.add("* use " + p[0] + " " + p[1] + " " + p[2]);
            } else if (c.has("player")) {
                JsonArray a = c.getAsJsonArray("area");
                int[] p = ints(a.get(0).getAsJsonArray()), q = ints(a.get(1).getAsJsonArray());
                out.add((c.get("player").getAsString().startsWith("B") ? "B" : "A") + " walk " + (p[0] + q[0]) / 2 + " " + p[1] + " " + (p[2] + q[2]) / 2);
            }
        }
        if (z.riddle.type() == EventData.Type.ANSWER) out.add("B answer " + z.accepted().iterator().next());
        return out;
    }

    /** What the present's own screen does on the server when its button is pressed (ServerBoundSetPresentPacket). */
    private static String packScreen(ServerPlayer p, BlockPos pos, String name) {
        var be = p.serverLevel().getBlockEntity(pos);
        try {
            for (var m : be.getClass().getMethods()) {
                if (!m.getName().equals("updateState") || m.getParameterCount() != 5) continue;
                m.invoke(be, true, name, p.getGameProfile().getName(), "", p);
                p.doCloseContainer();
                return null;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            return "das Geschenk lässt sich nicht packen: " + e;
        }
        return "das ist kein Geschenk";
    }

    private static int[] ints(JsonArray a) {
        return new int[] {(int) Math.floor(Double.parseDouble(a.get(0).getAsString())), (int) Math.floor(Double.parseDouble(a.get(1).getAsString())), (int) Math.floor(Double.parseDouble(a.get(2).getAsString()))};
    }

    private static BlockPos at(EventData.Station st, int x, int y, int z) {
        return BlockPos.containing(st.origin().x() + x, st.origin().y() + y, st.origin().z() + z);
    }

    /** One tick of a step: null while it goes on, "" when it is done, else why it cannot be done. */
    private static String act(MinecraftServer server, EventData.Station st, Session s, String line) {
        String[] w = line.trim().split("\\s+");
        if (w[0].equals("wait")) {
            s.wait = (int) (Double.parseDouble(w[1]) * 20);
            return "";
        }
        if (w[0].equals("*")) {
            // whoever of the two can get there
            for (int i = 0; i < 2; i++) {
                if (spot(s.role[i], at(st, num(w[2]), num(w[3]), num(w[4])), false) == null) continue;
                s.steps.set(s.at, (i == 0 ? "A" : "B") + line.trim().substring(1));
                return null;
            }
            return "keiner von beiden kommt heran";
        }
        EventPlay.Bot b = s.role[w[0].equals("B") ? 1 : 0];
        ServerPlayer p = b.entity;
        BlockPos pos = w.length >= 5 && w[2].matches("-?\\d+") && !List.of("take", "put").contains(w[1]) ? at(st, num(w[2]), num(w[3]), num(w[4])) : null;
        switch (w[1]) {
            case "walk" -> {
                return go(b, s, pos, false);
            }
            case "to" -> {
                return go(b, s, pos, true);
            }
            case "use", "hold", "throw", "frame", "mount", "open" -> {
                boolean far = w[1].equals("throw"), entity = w[1].equals("frame") || w[1].equals("mount");
                if (s.stage == 0) {
                    if (far ? PlayView.seenPoint(p, PlayView.sight(p.serverLevel()), p.serverLevel(), pos) != null : reaches(p, p.getEyePosition(), pos, entity)) {
                        s.stage = 2;
                        return null;
                    }
                    List<int[]> way = far ? null : spot(b, pos, entity);
                    if (way == null) return far ? "sieht das Ziel von " + rel(st, p) + " aus nicht" : "kommt von " + rel(st, p) + " aus an keinen Platz, von dem aus es zu erreichen und zu sehen ist";
                    EventPlay.follow(b, way);
                    s.stage = 1;
                    return null;
                }
                if (s.stage == 1) {
                    if (b.path != null) return null;
                    s.stage = 0;
                    return ++s.tries > 4 ? "bleibt auf dem Weg dorthin hängen, bei " + rel(st, p) : null;
                }
                String said = switch (w[1]) {
                    case "hold" -> EventPlay.hold(b, p, pos, w.length > 5 ? num(w[5]) : 3);
                    case "throw" -> {
                        BlockPos lamp = at(st, num(w[6]), num(w[7]), num(w[8]));
                        BlockState is = p.serverLevel().getBlockState(lamp);
                        if (s.watched == null) s.watched = is;
                        else if (!s.watched.equals(is)) {
                            s.watched = null;
                            yield null;
                        }
                        if (++s.count > 8) {
                            s.watched = null;
                            yield "Nach 8 Würfen hat sich " + w[6] + " " + w[7] + " " + w[8] + " nicht geändert";
                        }
                        s.wait = 35;
                        yield EventPlay.throwAt(b, p, pos);
                    }
                    case "frame" -> EventPlay.frame(b, p, pos, false);
                    case "mount" -> EventPlay.mount(b, p, pos);
                    default -> EventPlay.use(b, p, pos);
                };
                if (said == null) return "";
                if (w[1].equals("throw")) return said.startsWith("Geworfen") ? null : said;
                if (!said.startsWith("Benutzt") && !said.startsWith("Du hältst") && !said.startsWith("Aufgestiegen")) return said;
                s.wait = 8;
                int times = List.of("use", "frame").contains(w[1]) && w.length > 5 ? num(w[5]) : 1;
                return ++s.count >= times ? "" : null;
            }
            case "pack" -> {
                // "A pack 4 1 22 Lotte": its screen is open, the name written, the button pressed
                if (!p.containerMenu.getClass().getSimpleName().equals("PresentContainerMenu")) return "das Geschenk ist nicht offen";
                String why = packScreen(p, pos, line.trim().split("\\s+", 6)[5]);
                s.wait = 10;
                return why == null ? "" : why;
            }
            case "item" -> {
                for (int i = 0; i < 9; i++) {
                    ItemStack k = p.getInventory().getItem(i);
                    if (!k.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(k.getItem()).toString().equals(w[2])) {
                        EventPlay.hold(p, i + 1);
                        s.wait = 4;
                        return "";
                    }
                }
                return "hat " + w[2] + " nicht dabei";
            }
            case "take" -> {
                // "take 3 1" a place, "take minecraft:snowball 16" a thing
                s.wait = 4;
                String said = EventPlay.take(p, w[2].matches("\\d+") ? num(w[2]) : EventPlay.slotOf(p, w[2]), w.length > 3 ? num(w[3]) : -1);
                return said.startsWith("Genommen") ? "" : said;
            }
            case "put" -> {
                // "put minecraft:sugar 1 2": so many of the thing into that field (0: wherever it fits)
                s.wait = 4;
                int from = -1;
                for (int i = 0; i < 36; i++) {
                    ItemStack k = p.getInventory().getItem(i);
                    if (!k.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(k.getItem()).toString().equals(w[2])) from = i + 1;
                }
                if (from < 0) return "hat " + w[2] + " nicht dabei";
                String said = EventPlay.put(p, from, num(w[3]), w.length > 4 && num(w[4]) > 0 ? num(w[4]) : -1);
                return said.startsWith("Hineingelegt") ? "" : said;
            }
            case "close" -> {
                EventPlay.close(b, p);
                s.wait = 4;
                return "";
            }
            case "jump" -> {
                b.jump = 3;
                s.wait = 15;
                return "";
            }
            case "answer" -> {
                EventPlay.command(p, "jagd antwort " + line.substring(line.indexOf("answer") + 7).trim(), "");
                s.wait = 20;
                return "";
            }
            default -> {
                return "diesen Schritt gibt es nicht";
            }
        }
    }

    private static int num(String s) {
        return (int) Math.round(Double.parseDouble(s));
    }

    private static String go(EventPlay.Bot b, Session s, BlockPos pos, boolean straight) {
        ServerPlayer p = b.entity;
        double dx = pos.getX() + 0.5 - p.getX(), dz = pos.getZ() + 0.5 - p.getZ();
        if (b.path != null) return null;
        if (Math.abs(dx) < 0.8 && Math.abs(dz) < 0.8 && Math.abs(p.getY() - pos.getY()) < 1.6) return "";
        if (++s.tries > 4) return "bleibt stehen bei " + (p.getBlockX() - pos.getX()) + " " + (p.getBlockY() - pos.getY()) + " " + (p.getBlockZ() - pos.getZ()) + " neben dem Ziel";
        if (straight) {
            EventPlay.straight(b, p, pos.getX(), pos.getZ());
            return null;
        }
        String said = EventPlay.walk(b, p, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        return b.path == null && !said.startsWith("Du bist schon") ? said : null;
    }

    private static boolean reaches(ServerPlayer p, Vec3 eye, BlockPos pos, boolean entity) {
        if (entity) return eye.distanceTo(Vec3.atCenterOf(pos)) <= 2.9;
        return !(EventPlay.aim(p, eye, pos) instanceof String);
    }

    /** The way to the nearest place from which the player reaches and sees the block; null when there is none. */
    private static List<int[]> spot(EventPlay.Bot b, BlockPos pos, boolean entity) {
        ServerPlayer p = b.entity;
        Walk.Ground g = PlayView.ground(p.serverLevel(), b.hands);
        List<BlockPos> found = new ArrayList<>();
        for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) for (int dy = -5; dy <= 3; dy++) {
            BlockPos f = pos.offset(dx, dy, dz);
            if (!Walk.stand(g, f.getX(), f.getY(), f.getZ())) continue;
            if (reaches(p, new Vec3(f.getX() + 0.5, f.getY() + 1.62, f.getZ() + 0.5), pos, entity)) found.add(f);
        }
        if (found.isEmpty()) return null;
        // from the floor before from a ladder
        found.sort(java.util.Comparator.comparingDouble(f -> f.distSqr(p.blockPosition()) + f.distSqr(pos) * 0.5 + (g.climb(f.getX(), f.getY(), f.getZ()) ? 10_000 : 0)));
        for (int i = 0; i < Math.min(found.size(), 10); i++) {
            // the near ones first, then some from all round, for one on the wrong side of a wall
            BlockPos f = i < 5 ? found.get(i) : found.get((i - 4) * (found.size() - 1) / 5);
            List<int[]> way = Walk.path(g, p.getBlockX(), (int) Math.floor(p.getY() + 0.01), p.getBlockZ(), f.getX(), f.getY(), f.getZ(), true, 48, 40_000);
            if (way != null) return way.isEmpty() ? new ArrayList<>(Collections.singletonList(new int[] {f.getX(), f.getY(), f.getZ()})) : way;
        }
        return null;
    }
}
