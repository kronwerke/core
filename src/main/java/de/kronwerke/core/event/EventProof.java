package de.kronwerke.core.event;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Proof;
import de.kronwerke.core.event.logic.Puzzle;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.phys.AABB;

/**
 * The proof of a station in the world (/kw event station prove): every variant of its riddles is
 * set up as for a visit, what solves it is done (the levers pulled, the items that lie in the
 * station put where they belong), and the box put back. Found this way are the riddles nobody can
 * win: a condition that looks at the wrong block, a wanted item that lies nowhere, a place nobody
 * can stand in, a box that is solved before anybody did something or stays solved after the visit.
 * What a mechanism of the box works out (lamps on redstone, a pot that cooks) is named: that part
 * is tried by hand.
 *
 * It runs beside the game, a step every few ticks, like a visit: commands given while another
 * command runs only take effect after it, so nothing of this can be looked at inside of one.
 */
final class EventProof {
    /** Ticks a box gets to settle after its setup, after what was done in it, and after its reset. */
    private static final int SETTLE = 10;

    private record Play(EventData.Station station, Puzzle puzzle, String where) {
    }

    /** What was found out about one station so far. */
    private static final class Found {
        final Set<String> wrong = new LinkedHashSet<>(), byHand = new LinkedHashSet<>();
        int variants;
    }

    private static final Deque<Play> todo = new ArrayDeque<>();
    private static final Map<String, Found> found = new LinkedHashMap<>();
    private static CommandSourceStack asked;
    private static int step, wait;
    private static List<String> last = List.of();

    private EventProof() {
    }

    static int run(CommandContext<CommandSourceStack> c) {
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server.");
        String id = StringArgumentType.getString(c, "id").toLowerCase(Locale.ROOT);
        if (id.equals("result")) {
            if (!todo.isEmpty()) return fail(c, "Die Prüfung läuft noch, " + todo.size() + " Varianten stehen aus.");
            if (last.isEmpty()) return fail(c, "Noch nichts geprüft: /kw event station prove all");
            for (String l : last) c.getSource().sendSuccess(() -> Component.literal(l), false);
            return 1;
        }
        if (!todo.isEmpty()) return fail(c, "Es läuft schon eine Prüfung, " + todo.size() + " Varianten stehen aus.");
        Hunt h = EventMode.hunt();
        // the stations are set up and put back for it: not while somebody could be sent to one
        if (h.phase() == Hunt.Phase.SPREAD && !EventMode.stopped()) return fail(c, "Nicht, während die Jagd läuft (erst /kw event reset).");
        found.clear();
        for (EventData.Station s : h.data().stations()) {
            if (!id.equals("all") && !id.equals(s.id())) continue;
            Found f = new Found();
            f.wrong.addAll(Proof.check(s));
            found.put(s.id(), f);
            for (EventData.Riddle r : s.riddles()) {
                List<EventData.Variant> vs = r.variants().isEmpty() ? List.of(EventData.Variant.NONE) : r.variants();
                for (int v = 0; v < vs.size(); v++) {
                    f.variants++;
                    if (r.type() == EventData.Type.CONDITIONS) todo.add(new Play(s, new Puzzle(s, r, 2, new Random(v), vs.get(v)), "Variante " + (v + 1) + ": "));
                }
            }
        }
        if (found.isEmpty()) return fail(c, "Station " + id + " gibt es nicht.");
        asked = c.getSource();
        step = 0;
        wait = 0;
        int n = todo.size();
        c.getSource().sendSuccess(() -> Component.literal("Prüfe " + found.size() + " Stationen, " + n + " Varianten im Spiel, etwa " + (n * 3 * SETTLE / 20 + 1)
                + " Sekunden. Das Ergebnis kommt von selbst, noch einmal mit /kw event station prove result.").withStyle(ChatFormatting.GREEN), false);
        return 1;
    }

    /** Whether this station is the one being proven right now. */
    static boolean at(String station) {
        return asked != null && !todo.isEmpty() && todo.peek().station.id().equals(station);
    }

    static void clear() {
        todo.clear();
        found.clear();
        asked = null;
    }

    /** Every tick of the server: the next step of the variant whose turn it is. */
    static void tick(MinecraftServer server) {
        if (asked == null || wait-- > 0) return;
        wait = SETTLE;
        Play p = todo.peek();
        if (p == null) {
            report();
            return;
        }
        Found f = found.get(p.station.id());
        ServerLevel level = EventTrains.level(server, p.station.origin().dim());
        if (level == null) {
            f.wrong.add("die Welt " + p.station.origin().dim() + " gibt es nicht");
            todo.poll();
            return;
        }
        // a world without players falls asleep after a while, and loads no entities then
        level.resetEmptyTime();
        try {
            switch (step++) {
                case 0 -> {
                    EventPuzzles.hold(server, p.station);
                    if (!EventPuzzles.ready(server, p.station)) {
                        step = 0;
                        return;
                    }
                    EventPuzzles.forget(p.station.id());
                    EventPuzzles.run(server, p.station, p.puzzle.setup());
                }
                case 1 -> {
                    before(level, p, f);
                    act(level, p, f);
                }
                case 2 -> {
                    after(level, p, f);
                    EventPuzzles.run(server, p.station, p.puzzle.reset());
                    EventPuzzles.forget(p.station.id());
                }
                default -> {
                    step = 0;
                    todo.poll();
                    logic(server, level, p, f);
                    if (todo.isEmpty() || !todo.peek().station.id().equals(p.station.id())) EventPuzzles.release(server, p.station);
                    List<JsonObject> cs = things(p);
                    boolean left = !cs.isEmpty();
                    for (JsonObject cond : cs) left &= EventPuzzles.holds(level, p.station, null, cond);
                    if (left && cs.size() == p.puzzle.conditions().size()) f.wrong.add(p.where + "bleibt nach dem Besuch gelöst");
                }
            }
        } catch (RuntimeException e) {
            f.wrong.add(p.where + "die Prüfung brach ab: " + e);
            step = 0;
            todo.poll();
        }
    }

    /** A station whose logic runs at a marker has exactly one, and the switch that lets the logic run at all is on. */
    private static void logic(MinecraftServer server, ServerLevel level, Play p, Found f) {
        String id = p.station.id();
        if (server.getFunctions().get(ResourceLocation.fromNamespaceAndPath("kwevent", "logic/" + id)).isEmpty()) return;
        var at = new AABB(BlockPos.containing(p.station.origin().x(), p.station.origin().y(), p.station.origin().z())).inflate(3);
        int n = level.getEntitiesOfClass(net.minecraft.world.entity.Marker.class, at, e -> e.getTags().contains("kwevent.p" + id)).size();
        if (n != 1) f.wrong.add("ihre Logik hat " + n + " Marker statt einem (/kw event station build " + id + ")");
        if (!EventMode.logicOn()) f.wrong.add("die Logik der Stationen ist aus (scoreboard players set #on kw.t 1)");
    }

    /** The conditions about things, not about where somebody stands. */
    private static List<JsonObject> things(Play p) {
        return p.puzzle.conditions().stream().filter(c -> !c.has("player")).toList();
    }

    private static BlockPos at(Play p, JsonObject cond) {
        return EventPuzzles.rel(p.station, cond.getAsJsonArray(cond.has("block") ? "block" : "container"));
    }

    /** The box as a group finds it: not solved, the blocks there, the places free, the wanted items somewhere. */
    private static void before(ServerLevel level, Play p, Found f) {
        int held = 0;
        List<JsonObject> all = p.puzzle.conditions();
        for (JsonObject cond : all) {
            if (cond.has("player")) {
                if (!standable(level, EventPuzzles.area(p.station, cond.getAsJsonArray("area")))) f.wrong.add(p.where + "niemand kann stehen, wo " + cond.get("player").getAsString() + " stehen soll");
                continue;
            }
            if (EventPuzzles.holds(level, p.station, null, cond)) held++;
            if (cond.has("block") && cond.has("is")) {
                String there = BuiltInRegistries.BLOCK.getKey(level.getBlockState(at(p, cond)).getBlock()).toString();
                if (!there.equals(cond.get("is").getAsString())) f.wrong.add(p.where + "an " + at(p, cond).toShortString() + " steht " + there + ", nicht " + cond.get("is").getAsString());
                else if (!(level.getBlockState(at(p, cond)).getBlock() instanceof LeverBlock)) f.byHand.add(there.substring(there.indexOf(':') + 1));
            }
        }
        if (held == all.size()) f.wrong.add(p.where + "ist schon gelöst, bevor jemand etwas tut");
    }

    /** What players do about it: pull the levers, carry the items that lie in the station. */
    private static void act(ServerLevel level, Play p, Found f) {
        List<JsonObject> all = things(p), gifts = all.stream().filter(c -> c.has("gift")).toList();
        // all of them out of the presents first, then packed for whoever they are for
        for (JsonObject cond : gifts) {
            String item = cond.get("item").getAsString();
            if (take(level, p.station, item).isEmpty()) f.wrong.add(p.where + item + " liegt nirgends in der Station");
        }
        if (!gifts.isEmpty() && EventPuzzles.fulfil(level, p.station, null, gifts, u -> false) > 0) f.wrong.add(p.where + "nicht genug Geschenke für alle");
        for (JsonObject cond : all) {
            if (EventPuzzles.holds(level, p.station, null, cond)) continue;
            if (cond.has("gift")) continue;
            if (cond.has("dug")) {
                if (!EventPuzzles.diggable(level, p.station, cond)) f.wrong.add(p.where + "am Schatz ist kein Boden zum Graben");
                EventPuzzles.fulfil(level, p.station, null, List.of(cond), u -> false);
                continue;
            }
            if (cond.has("block") && level.getBlockState(at(p, cond)).getBlock() instanceof LeverBlock lever) {
                lever.pull(level.getBlockState(at(p, cond)), level, at(p, cond), null);
            } else if (cond.has("container")) {
                String item = cond.get("item").getAsString();
                ItemStack got = take(level, p.station, item);
                if (got.isEmpty()) {
                    if (p.puzzle.riddle.extra().deposit().isEmpty()) f.byHand.add("etwas herstellen");
                    else f.wrong.add(p.where + item + " liegt nirgends in der Station");
                } else if (!EventPuzzles.insert(level, at(p, cond), got)) {
                    f.wrong.add(p.where + item + " passt nicht hinein");
                }
            }
        }
    }

    /** What was done has to count. */
    private static void after(ServerLevel level, Play p, Found f) {
        for (JsonObject cond : things(p)) {
            boolean lever = cond.has("block") && level.getBlockState(at(p, cond)).getBlock() instanceof LeverBlock;
            boolean carried = cond.has("container") && !p.puzzle.riddle.extra().deposit().isEmpty();
            if ((lever || carried || cond.has("gift") || cond.has("dug")) && !EventPuzzles.holds(level, p.station, null, cond)) f.wrong.add(p.where + "gilt nicht, obwohl es getan ist: " + cond);
        }
    }

    private static void report() {
        List<String> out = new ArrayList<>();
        int good = 0;
        for (var e : found.entrySet()) {
            Found f = e.getValue();
            if (f.wrong.isEmpty()) good++;
            EventData.Station s = EventMode.hunt().data().station(e.getKey());
            out.add("Station " + e.getKey() + (s == null ? "" : " (" + de.kronwerke.core.village.logic.Texts.pick(s.name(), "de") + ")") + ": "
                    + (f.wrong.isEmpty() ? "alle " + f.variants + " Varianten in Ordnung" : f.wrong.size() + " Fehler")
                    + (f.byHand.isEmpty() ? "." : ", von Hand zu prüfen: " + String.join(", ", f.byHand) + "."));
            f.wrong.stream().limit(8).forEach(w -> out.add("  " + w));
        }
        boolean all = good == found.size();
        out.add(good + " von " + found.size() + " Stationen ohne Fehler.");
        last = List.copyOf(out);
        for (String l : last) KronwerkeCore.LOGGER.info("event: {}", l);
        CommandSourceStack to = asked;
        asked = null;
        if (to.getEntity() != null) for (String l : last) to.sendSuccess(() -> Component.literal(l).withStyle(l.contains("Fehler,") || l.endsWith(" Fehler.") && !all ? ChatFormatting.RED : ChatFormatting.WHITE), false);
    }

    /** One of the item out of a container of the station's box, as a player fetches it; empty when it lies nowhere. */
    private static ItemStack take(ServerLevel level, EventData.Station s, String item) {
        int b = (int) Math.ceil(s.box()) + 2;
        BlockPos mid = BlockPos.containing(s.pos().x(), s.pos().y(), s.pos().z());
        for (int cx = (mid.getX() - b) >> 4; cx <= (mid.getX() + b) >> 4; cx++) {
            for (int cz = (mid.getZ() - b) >> 4; cz <= (mid.getZ() + b) >> 4; cz++) {
                for (var be : List.copyOf(level.getChunk(cx, cz).getBlockEntities().values())) {
                    if (!(be instanceof Container ct)) continue;
                    for (int i = 0; i < ct.getContainerSize(); i++) {
                        ItemStack there = ct.getItem(i);
                        if (!there.isEmpty() && BuiltInRegistries.ITEM.getKey(there.getItem()).equals(ResourceLocation.parse(item))) return ct.removeItem(i, 1);
                    }
                }
            }
        }
        return ItemStack.EMPTY;
    }

    /** Whether somebody can stand anywhere in the area: feet and head free, something to stand on. */
    private static boolean standable(ServerLevel level, AABB a) {
        for (BlockPos p : BlockPos.betweenClosed((int) a.minX, (int) a.minY, (int) a.minZ, (int) a.maxX - 1, (int) a.maxY - 1, (int) a.maxZ - 1)) {
            if (!level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty() && level.getBlockState(p).getCollisionShape(level, p).isEmpty()
                    && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()) return true;
        }
        return false;
    }

    private static int fail(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendFailure(Component.literal(msg));
        return 0;
    }
}
