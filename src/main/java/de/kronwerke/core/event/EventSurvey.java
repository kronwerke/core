package de.kronwerke.core.event;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.EventData.Pos;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Two surveys of what was built for the hunt, spread over the ticks:
 * <ul>
 * <li>compare: every block of a station (or the lobby) against the structures its build function
 * places. What is missing, left over or changed is named by kind and place, every single one in
 * kronwerke/event/compare-&lt;id&gt;.csv.</li>
 * <li>reach: every place a player's body gets to on foot (steps, jumps, gaps, ladders, falls of
 * any depth), from where the players are set down. It tells how far that goes beyond the box,
 * and the places one gets into and not out of again. The places go into
 * kronwerke/event/reach-&lt;id&gt;.csv for a map.</li>
 * </ul>
 * And the building itself, the same way: piece by piece, so the server neither stands still nor
 * runs out of memory over it.
 */
public final class EventSurvey {
    private static final Deque<Job> jobs = new ArrayDeque<>();
    private static CommandSourceStack asked;
    /** The free memory a step wants, and the ticks it has waited for it. */
    private static final long ROOM = 1_200L << 20;
    private static int waited;
    private static boolean tight;

    private interface Job {
        /** Some of the work; true when there is no more. */
        boolean step(MinecraftServer server);
    }

    private EventSurvey() {
    }

    static void clear() {
        for (Job j : jobs) {
            Scene s = j instanceof Build b ? b.scene : j instanceof Compare k ? k.scene : null;
            if (s != null) s.release();
        }
        jobs.clear();
        asked = null;
        waited = 0;
    }

    static void tick(MinecraftServer server) {
        Job j = jobs.peek();
        if (j == null) return;
        // the hunt goes first: a step needs room in the memory, and the chunks it loaded have to leave again
        int t = server.getTickCount();
        if (t % 20 == 0) tight = tight();
        if (tight) {
            // an idle server collects nothing by itself, and the number stays as it is
            if (++waited == 100) System.gc();
            if (waited > 1200) {
                say("abgebrochen: zu wenig freier Speicher auf dem Server.");
                clear();
            }
            return;
        }
        if (!(j instanceof Reach) && t % 20 != 0) return;
        waited = 0;
        boolean end;
        try {
            end = j.step(server);
        } catch (RuntimeException e) {
            KronwerkeCore.LOGGER.warn("event: a survey broke", e);
            end = true;
        }
        if (end) jobs.poll();
    }

    /** Whether little is free after the last collection; what merely waits to be collected does not count. */
    private static boolean tight() {
        long kept = 0;
        for (var pool : java.lang.management.ManagementFactory.getMemoryPoolMXBeans()) {
            if (pool.getType() != java.lang.management.MemoryType.HEAP) continue;
            var u = pool.getCollectionUsage();
            if (u != null) kept += u.getUsed();
        }
        long most = Runtime.getRuntime().maxMemory();
        return most - kept < Math.min(ROOM, most / 5);
    }

    private static void write(String file, CharSequence text) {
        try {
            Path dir = Path.of("kronwerke", "event");
            Files.createDirectories(dir);
            Files.writeString(dir.resolve(file), text, StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            KronwerkeCore.LOGGER.warn("event: {} was not written: {}", file, e.toString());
        }
    }

    private static void say(String line) {
        KronwerkeCore.LOGGER.info("event: survey: {}", line);
        if (asked != null) asked.sendSuccess(() -> Component.literal(line), false);
    }

    static int run(CommandContext<CommandSourceStack> c, boolean reach) {
        CommandSourceStack s = c.getSource();
        if (!EventMode.on()) {
            s.sendFailure(Component.literal("Keine Jagd auf diesem Server."));
            return 0;
        }
        String id = StringArgumentType.getString(c, "id").toLowerCase(Locale.ROOT);
        EventData d = EventMode.hunt().data();
        int n = 0;
        for (EventData.Station st : d.stations()) {
            if (!id.equals("all") && !id.equals(st.id())) continue;
            jobs.add(reach ? Reach.station(st) : new Compare(st.id(), st.meta().build(), st.origin(), st.car() == null ? List.of() : List.of(st.car())));
            n++;
        }
        if (id.equals("all") || id.equals("lobby")) {
            if (reach) jobs.add(Reach.lobby(d));
            else if (!d.lobby().build().isEmpty()) jobs.add(new Compare("lobby", d.lobby().build(), d.lobby().origin(), d.trains().lobbyCars()));
            n++;
        }
        if (n == 0) {
            s.sendFailure(Component.literal("Station " + id + " gibt es nicht."));
            return 0;
        }
        asked = s;
        int all = n;
        s.sendSuccess(() -> Component.literal((reach ? "Begehung" : "Vergleich") + " von " + all + " Orten läuft, das Ergebnis kommt hier und im Log."), false);
        return 1;
    }

    // ---- build ----

    /** /kw event station build: the buildings again from their files, piece by piece over the ticks. */
    static int build(CommandContext<CommandSourceStack> c, String id) {
        CommandSourceStack s = c.getSource();
        EventData d = EventMode.hunt().data();
        int n = 0;
        for (EventData.Station st : d.stations()) {
            if (!id.equals("all") && !id.equals(st.id())) continue;
            if (st.meta().build().isEmpty()) {
                s.sendSuccess(() -> Component.literal("Station " + st.id() + " hat keine build-Funktion."), false);
                continue;
            }
            jobs.add(new Build(st.id(), st.meta().build(), st.origin(), st.car() == null ? List.of() : List.of(st.car())));
            n++;
        }
        if ((id.equals("all") || id.equals("lobby")) && !d.lobby().build().isEmpty()) {
            jobs.add(new Build("lobby", d.lobby().build(), d.lobby().origin(), d.trains().lobbyCars()));
            n++;
        }
        if (n == 0) {
            s.sendFailure(Component.literal("Station " + id + " gibt es nicht."));
            return 0;
        }
        asked = s;
        int all = n;
        s.sendSuccess(() -> Component.literal("Bau von " + all + " Orten läuft, das Ergebnis kommt hier und im Log."), false);
        return 1;
    }

    private static final class Build implements Job {
        final String id, build;
        final Pos origin;
        final List<EventData.Car> cars;
        Deque<String> lines;
        Scene scene;
        int pieces, failed, gone;
        final List<String> why = new ArrayList<>();

        Build(String id, String build, Pos origin, List<EventData.Car> cars) {
            this.id = id;
            this.build = build;
            this.origin = origin;
            this.cars = cars;
        }

        @Override
        public boolean step(MinecraftServer server) {
            ServerLevel level = EventTrains.level(server, origin.dim());
            if (lines == null) {
                List<String> l = level == null ? null : function(server, build);
                if (l == null) {
                    say(id + ": die Baufunktion " + build + " ist nicht da.");
                    return true;
                }
                lines = new ArrayDeque<>(l);
                scene = new Scene(level, server, origin, l);
                return false;
            }
            // the old pictures, figures and markers go first, whoever set them and wherever: a function's own kill
            // finds nothing in chunks that are not loaded yet, and every build put another set over the last one
            if (gone == 0) {
                if (!scene.ready()) return false;
                for (var e : scene.deco()) {
                    e.discard();
                    gone++;
                }
                gone++;
                return false;
            }
            BlockPos o = BlockPos.containing(origin.x(), origin.y(), origin.z());
            for (int i = 0; i < 40; i++) {
                String line = lines.poll();
                if (line == null) {
                    for (EventData.Car car : cars) {
                        String err = EventSetup.placeCar(server, EventMode.hunt().data(), car);
                        if (err != null) why.add(err);
                    }
                    EventTrains.forgetDoors();
                    scene.release();
                    say(id + ": gebaut aus " + pieces + " Stücken, " + cars.size() + " Wagen, vorher " + (gone - 1) + " Bilder und Figuren entfernt" + (failed == 0 && why.isEmpty() ? "" : ", NICHT gesetzt: " + failed + " " + why));
                    return true;
                }
                Matcher m = PLACE.matcher(line);
                boolean piece = m.matches();
                String name = piece ? m.group(1) : null;
                if (piece) {
                    CompoundTag t = Compare.file(server, name);
                    ListTag size = t == null ? new ListTag() : t.getList("size", Tag.TAG_INT);
                    int x = o.getX() + Compare.n(m.group(2)), z = o.getZ() + Compare.n(m.group(4));
                    // the game refuses to place into chunks that are not loaded
                    for (int cx = x >> 4; cx <= x + size.getInt(0) >> 4; cx++) for (int cz = z >> 4; cz <= z + size.getInt(2) >> 4; cz++) level.getChunk(cx, cz);
                    pieces++;
                }
                boolean[] ok = {false};
                var src = server.createCommandSourceStack().withLevel(level).withPosition(net.minecraft.world.phys.Vec3.atLowerCornerOf(o)).withSuppressedOutput().withPermission(4)
                        .withCallback((success, result) -> ok[0] |= success);
                server.getCommands().performPrefixedCommand(src, line);
                if (piece) {
                    // a structure is large and kept by the game until the server stops
                    level.getStructureManager().remove(ResourceLocation.parse(name));
                    if (!ok[0]) {
                        failed++;
                        if (why.size() < 5) why.add(name);
                    }
                    return false;
                }
            }
            return false;
        }
    }

    /** The chunks a build function fills, held with their entities while somebody works on them. */
    private static final class Scene {
        private static final net.minecraft.server.level.TicketType<net.minecraft.world.level.ChunkPos> HELD =
                net.minecraft.server.level.TicketType.create("kronwerke_scene", java.util.Comparator.comparingLong(net.minecraft.world.level.ChunkPos::toLong));
        final ServerLevel level;
        final net.minecraft.world.phys.AABB box;
        final List<net.minecraft.world.level.ChunkPos> chunks = new ArrayList<>();
        int asked;

        Scene(ServerLevel level, MinecraftServer server, Pos origin, List<String> lines) {
            this.level = level;
            BlockPos o = BlockPos.containing(origin.x(), origin.y(), origin.z());
            net.minecraft.world.phys.AABB b = new net.minecraft.world.phys.AABB(o);
            for (String l : lines) {
                Matcher m = PLACE.matcher(l);
                if (!m.matches()) continue;
                CompoundTag t = Compare.file(server, m.group(1));
                if (t == null) continue;
                ListTag size = t.getList("size", Tag.TAG_INT);
                BlockPos at = o.offset(Compare.n(m.group(2)), Compare.n(m.group(3)), Compare.n(m.group(4)));
                b = b.minmax(new net.minecraft.world.phys.AABB(at.getX(), at.getY(), at.getZ(), at.getX() + size.getInt(0), at.getY() + size.getInt(1), at.getZ() + size.getInt(2)));
            }
            box = b;
            for (int x = (int) b.minX >> 4; x <= (int) b.maxX >> 4; x++) for (int z = (int) b.minZ >> 4; z <= (int) b.maxZ >> 4; z++) chunks.add(new net.minecraft.world.level.ChunkPos(x, z));
            for (var c : chunks) level.getChunkSource().addRegionTicket(HELD, c, 1, c);
        }

        /** Whether all entities are there; after half a minute it is as good as it gets. */
        boolean ready() {
            if (++asked > 30) return true;
            for (var c : chunks) if (!level.areEntitiesLoaded(c.toLong())) return false;
            return true;
        }

        /** What a build sets besides blocks: pictures, frames, figures, markers, and what lies about. */
        List<net.minecraft.world.entity.Entity> deco() {
            return level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, box.inflate(1), e -> e instanceof net.minecraft.world.entity.decoration.HangingEntity
                    || e instanceof net.minecraft.world.entity.decoration.ArmorStand || e instanceof net.minecraft.world.entity.Display || e instanceof net.minecraft.world.entity.Marker
                    || e instanceof net.minecraft.world.entity.item.ItemEntity || e instanceof net.minecraft.world.entity.vehicle.AbstractMinecart
                    || e instanceof net.minecraft.world.entity.animal.SnowGolem);
        }

        void release() {
            for (var c : chunks) level.getChunkSource().removeRegionTicket(HELD, c, 1, c);
        }
    }

    /** The commands of a function of the datapacks, without its comments; null when there is none. */
    private static List<String> function(MinecraftServer server, String name) {
        ResourceLocation f = ResourceLocation.tryParse(name);
        var res = f == null ? java.util.Optional.<net.minecraft.server.packs.resources.Resource>empty()
                : server.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(f.getNamespace(), "function/" + f.getPath() + ".mcfunction"));
        if (res.isEmpty()) return null;
        List<String> out = new ArrayList<>();
        try (var r = res.get().openAsReader()) {
            for (String l; (l = r.readLine()) != null; ) if (!l.isBlank() && !l.startsWith("#")) out.add(l.trim());
        } catch (java.io.IOException e) {
            return null;
        }
        return out;
    }

    // ---- compare ----

    private record Piece(String template, int x, int y, int z) {
    }

    private static final Pattern PLACE = Pattern.compile("^place template (\\S+) ~(-?\\d*) ~(-?\\d*) ~(-?\\d*)\\s*$");

    private static final class Compare implements Job {
        final String id, build;
        final Pos origin;
        Deque<Piece> pieces;
        Scene scene;
        long blocks, wrong;
        final Map<String, Integer> kinds = new HashMap<>();
        final Map<String, List<BlockPos>> where = new HashMap<>();
        final List<String> worst = new ArrayList<>();
        final Set<BlockPos> car;
        final Map<String, Integer> unknown = new java.util.TreeMap<>();
        /** Every difference, for the file. */
        final StringBuilder csv = new StringBuilder("x,y,z,build,world\n");

        Compare(String id, String build, Pos origin, List<EventData.Car> cars) {
            this.id = id;
            this.build = build;
            this.origin = origin;
            this.car = new HashSet<>();
            for (EventData.Car c : cars) car.addAll(EventTrains.shell(c, EventMode.hunt().rules().car()));
        }

        @Override
        public boolean step(MinecraftServer server) {
            if (pieces == null) {
                pieces = new ArrayDeque<>();
                List<String> lines = function(server, build);
                if (lines == null) {
                    say(id + ": die Baufunktion " + build + " ist nicht da.");
                    return true;
                }
                for (String l : lines) {
                    Matcher m = PLACE.matcher(l);
                    if (m.matches()) pieces.add(new Piece(m.group(1), n(m.group(2)), n(m.group(3)), n(m.group(4))));
                }
                ServerLevel level = EventTrains.level(server, origin.dim());
                if (level != null) scene = new Scene(level, server, origin, lines);
                return pieces.isEmpty();
            }
            Piece p = pieces.poll();
            if (p == null) {
                if (scene != null && !scene.ready()) return false;
                List<String> hung = scene == null ? List.of() : hangings(scene, BlockPos.containing(origin.x(), origin.y(), origin.z()));
                if (scene != null) scene.release();
                StringBuilder b = new StringBuilder(id + ": " + wrong + " von " + blocks + " Blöcken anders als im Bau");
                for (String w : worst) b.append("\n  Stück ").append(w);
                hung.forEach(l -> b.append("\n  ").append(l));
                unknown.forEach((k, n) -> b.append("\n  kennt das Spiel nicht: ").append(n).append("x ").append(k));
                kinds.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(14).forEach(e -> {
                    b.append("\n  ").append(e.getValue()).append("x ").append(e.getKey()).append(", bei");
                    for (BlockPos q : where.get(e.getKey())) b.append(' ').append(q.getX()).append(' ').append(q.getY()).append(' ').append(q.getZ()).append(';');
                });
                write("compare-" + id + ".csv", csv);
                say(b.toString());
                return true;
            }
            ServerLevel level = EventTrains.level(server, origin.dim());
            if (level == null) return true;
            // the file itself, not through the game's structure manager: that one converts the whole
            // structure first and keeps it, which takes gigabytes over an evening's worth of buildings
            CompoundTag t = file(server, p.template);
            if (t == null) {
                worst.add(p.template + " fehlt");
                return false;
            }
            List<BlockState> palette = new ArrayList<>();
            for (Tag e : t.contains("palettes", Tag.TAG_LIST) ? t.getList("palettes", Tag.TAG_LIST).getList(0) : t.getList("palette", Tag.TAG_COMPOUND))
                palette.add(NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), (CompoundTag) e));
            // a block or a property the game does not know: it places air or the plain state and says nothing
            Map<Integer, String> odd = new HashMap<>();
            ListTag names = t.contains("palettes", Tag.TAG_LIST) ? t.getList("palettes", Tag.TAG_LIST).getList(0) : t.getList("palette", Tag.TAG_COMPOUND);
            for (int i = 0; i < names.size(); i++) {
                String o2 = odd(names.getCompound(i));
                if (o2 != null) odd.put(i, o2);
            }
            BlockPos o = BlockPos.containing(origin.x() + p.x, origin.y() + p.y, origin.z() + p.z);
            long bad = 0, all = 0;
            for (Tag e : t.getList("blocks", Tag.TAG_COMPOUND)) {
                CompoundTag b = (CompoundTag) e;
                BlockState was = palette.get(b.getInt("state"));
                String o2 = odd.get(b.getInt("state"));
                if (o2 != null) unknown.merge(o2, 1, Integer::sum);
                if (was.is(Blocks.STRUCTURE_VOID)) continue;
                all++;
                ListTag q = b.getList("pos", Tag.TAG_INT);
                BlockPos at = o.offset(q.getInt(0), q.getInt(1), q.getInt(2));
                BlockState is = level.getBlockState(at);
                if (is.getBlock() == was.getBlock()) continue;
                // the weather's and the grass's own doing, and the train standing at the platform
                if (weather(is) && weather(was) || car.contains(at)) continue;
                bad++;
                String kind = name(was) + " -> " + name(is);
                kinds.merge(kind, 1, Integer::sum);
                if (bad <= 5000) csv.append((int) (at.getX() - Math.floor(origin.x()))).append(',').append((int) (at.getY() - Math.floor(origin.y()))).append(',')
                        .append((int) (at.getZ() - Math.floor(origin.z()))).append(',').append(name(was)).append(',').append(name(is)).append('\n');
                List<BlockPos> at3 = where.computeIfAbsent(kind, k -> new ArrayList<>());
                if (at3.size() < 3) at3.add(at.subtract(BlockPos.containing(origin.x(), origin.y(), origin.z())));
            }
            blocks += all;
            wrong += bad;
            if (bad * 50 > all) worst.add(p.template + ": " + bad + " von " + all);
            return false;
        }

        private static String odd(CompoundTag e) {
            String name = e.getString("Name");
            ResourceLocation id = ResourceLocation.tryParse(name);
            if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) return name;
            var def = BuiltInRegistries.BLOCK.get(id).getStateDefinition();
            CompoundTag props = e.getCompound("Properties");
            for (String k : props.getAllKeys()) {
                var p = def.getProperty(k);
                if (p == null || p.getValue(props.getString(k)).isEmpty()) return name + "[" + k + "=" + props.getString(k) + "]";
            }
            return null;
        }

        /** Frames and pictures: how many, and which hang twice, in a block or on nothing (theirs are fixed, so the game leaves them floating). */
        private static List<String> hangings(Scene s, BlockPos o) {
            List<String> out = new ArrayList<>();
            Set<String> there = new HashSet<>();
            int n = 0;
            for (var e : s.deco()) {
                if (!(e instanceof net.minecraft.world.entity.decoration.HangingEntity h)) continue;
                n++;
                BlockPos at = h.getPos(), q = at.subtract(o);
                String where = "Rahmen bei " + q.getX() + " " + q.getY() + " " + q.getZ();
                if (!there.add(at.toShortString() + h.getDirection())) out.add(where + ": doppelt");
                BlockPos wall = at.relative(h.getDirection().getOpposite());
                if (s.level.getBlockState(at).isCollisionShapeFullBlock(s.level, at)) out.add(where + ": steckt in " + name(s.level.getBlockState(at)));
                else if (!s.level.getBlockState(wall).isFaceSturdy(s.level, wall, h.getDirection(), net.minecraft.world.level.block.SupportType.CENTER)) out.add(where + ": hängt in der Luft, dahinter " + name(s.level.getBlockState(wall)));
            }
            int bad = out.size();
            if (bad > 12) {
                out.subList(12, bad).clear();
                out.add("und " + (bad - 12) + " weitere");
            }
            out.add(0, n + " Rahmen, " + bad + " davon falsch");
            return out;
        }

        private static CompoundTag file(MinecraftServer server, String template) {
            ResourceLocation id = ResourceLocation.parse(template);
            var res = server.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "structure/" + id.getPath() + ".nbt"));
            if (res.isEmpty()) return null;
            try (var in = res.get().open()) {
                return NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
            } catch (java.io.IOException e) {
                return null;
            }
        }

        private static int n(String s) {
            return s.isEmpty() ? 0 : Integer.parseInt(s);
        }

        private static boolean weather(BlockState s) {
            return s.isAir() || s.is(Blocks.SNOW) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT) || s.is(Blocks.ICE) || s.is(Blocks.WATER);
        }

        private static String name(BlockState s) {
            return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        }
    }

    // ---- reach ----

    /** A place to stand: the column, and the height of the feet in sixteenths. */
    private record Spot(int x, int z, int feet) {
        double y() {
            return feet / 16.0;
        }
    }

    private static final class Reach implements Job {
        final String id, dim;
        final List<Vec> from;
        final double cx, cy, cz, box;
        final int most;
        /** Where the players are held (EventFence), from a corner; empty: everywhere. */
        final List<double[]> area;
        final double ox, oy, oz;
        ServerLevel level;
        final Deque<Spot> open = new ArrayDeque<>();
        final Map<Spot, Integer> index = new LinkedHashMap<>();
        final List<Spot> spots = new ArrayList<>();
        final List<int[]> edges = new ArrayList<>();
        final List<String> out = new ArrayList<>();
        final Set<Long> voids = new HashSet<>();
        int far;

        private record Vec(double x, double y, double z) {
        }

        private Reach(String id, String dim, List<Vec> from, double cx, double cy, double cz, double box, int most, List<double[]> area, Pos corner) {
            this.id = id;
            this.dim = dim;
            this.from = from;
            this.cx = cx;
            this.cy = cy;
            this.cz = cz;
            this.box = box;
            this.most = most;
            this.area = area;
            this.ox = corner == null ? 0 : corner.x();
            this.oy = corner == null ? 0 : corner.y();
            this.oz = corner == null ? 0 : corner.z();
        }

        static Reach station(EventData.Station s) {
            List<Vec> from = new ArrayList<>();
            // the places are given from the build's corner
            Pos o = s.origin();
            s.meta().spawns().values().forEach(p -> from.add(new Vec(o.x() + p.x(), o.y() + p.y(), o.z() + p.z())));
            if (from.isEmpty()) from.add(new Vec(s.pos().x(), s.pos().y(), s.pos().z()));
            return new Reach(s.id(), s.origin().dim(), from, s.pos().x(), s.pos().y(), s.pos().z(), s.box(), 60_000, s.meta().area(), s.origin());
        }

        static Reach lobby(EventData d) {
            Pos l = d.rules().lobby();
            return new Reach("lobby", l.dim(), List.of(new Vec(l.x(), l.y(), l.z())), l.x(), l.y(), l.z(), 60, 250_000, d.lobby().area(), null);
        }

        @Override
        public boolean step(MinecraftServer server) {
            if (level == null) {
                level = EventTrains.level(server, dim);
                if (level == null) return true;
                for (Vec v : from) {
                    Spot s = land((int) Math.floor(v.x), (int) Math.floor(v.z), v.y + 0.6);
                    if (s != null) add(s, -1);
                }
                if (open.isEmpty()) {
                    say(id + ": am Startpunkt kann man nicht stehen.");
                    return true;
                }
            }
            long end = System.nanoTime() + 30_000_000L;
            while (!open.isEmpty() && System.nanoTime() < end) {
                Spot s = open.poll();
                around(s, index.get(s));
                if (spots.size() > most) {
                    out.add("mehr als " + most + " Plätze, abgebrochen");
                    open.clear();
                }
            }
            if (!open.isEmpty()) return false;
            report();
            return true;
        }

        private void add(Spot s, int by) {
            if (!EventData.holds(area, s.x + 0.5 - ox, s.y() - oy, s.z + 0.5 - oz)) return;
            Integer i = index.get(s);
            if (i == null) {
                index.put(s, i = spots.size());
                spots.add(s);
                open.add(s);
                boolean beyond = Math.abs(s.x + 0.5 - cx) > box || Math.abs(s.z + 0.5 - cz) > box;
                if (beyond) far++;
            }
            if (by >= 0 && by != i) edges.add(new int[] {by, i});
        }

        private VoxelShape shape(int x, int y, int z) {
            BlockPos p = new BlockPos(x, y, z);
            return level.getBlockState(p).getCollisionShape(level, p, CollisionContext.empty());
        }

        private boolean holds(int x, int y, int z) {
            BlockPos p = new BlockPos(x, y, z);
            BlockState s = level.getBlockState(p);
            return s.is(net.minecraft.tags.BlockTags.CLIMBABLE) || s.getFluidState().is(net.minecraft.tags.FluidTags.WATER);
        }

        /** The top of what is in this block under the middle of the column, or nothing. */
        private double top(int x, int y, int z) {
            return shape(x, y, z).max(Direction.Axis.Y, 0.5, 0.5);
        }

        private boolean body(double x, double y, double z, double height) {
            return level.noCollision(new AABB(x - 0.29, y + 0.01, z - 0.29, x + 0.29, y + height, z + 0.29));
        }

        /** Where one comes to stand in this column, falling from a height; null when there is nothing down to the void. */
        private Spot land(int x, int z, double y) {
            for (int b = (int) Math.floor(y); b >= level.getMinBuildHeight(); b--) {
                if (holds(x, b, z)) return new Spot(x, z, b * 16);
                double t = top(x, b, z);
                if (t <= 0 || b + t > y + 0.001) continue;
                return body(x + 0.5, b + t, z + 0.5, 1.79) ? new Spot(x, z, (int) Math.round((b + t) * 16)) : null;
            }
            return null;
        }

        private boolean bottomless(int x, int z, double y) {
            for (int b = (int) Math.floor(y); b >= level.getMinBuildHeight(); b--) if (!level.getBlockState(new BlockPos(x, b, z)).isAir()) return false;
            return true;
        }

        private void around(Spot s, int me) {
            double y = s.y();
            boolean hang = holds(s.x, s.feet >> 4, s.z) && (s.feet & 15) == 0;
            if (hang) {
                if (body(s.x + 0.5, y + 1, s.z + 0.5, 1.79) && (holds(s.x, (s.feet >> 4) + 1, s.z) || top(s.x, s.feet >> 4, s.z) >= 0)) add(new Spot(s.x, s.z, s.feet + 16), me);
                if (holds(s.x, (s.feet >> 4) - 1, s.z)) add(new Spot(s.x, s.z, s.feet - 16), me);
            }
            boolean jump = body(s.x + 0.5, y + 1.2, s.z + 0.5, 1.79);
            for (Direction d : Direction.Plane.HORIZONTAL) {
                for (int far = 1; far <= 4; far++) {
                    int x = s.x + d.getStepX() * far, z = s.z + d.getStepZ() * far;
                    if (far > 1 && !jump) break;
                    double rise = far == 1 ? jump ? 1.2 : 0.6 : far == 2 ? 1.0 : far == 3 ? 0.1 : -0.4;
                    // the highest place one gets onto, then what one falls to
                    Spot to = null;
                    for (int b = (int) Math.floor(y + rise); b >= (int) Math.floor(y) - 1 && to == null; b--) {
                        double t = top(x, b, z);
                        double h = b + t;
                        if (t > 0 && h <= y + rise + 0.001 && h >= y - 0.6 && body(x + 0.5, h, z + 0.5, 1.79)) to = new Spot(x, z, (int) Math.round(h * 16));
                    }
                    double over = to == null ? y : Math.max(y, to.y());
                    if (far > 1) over = Math.max(over, y) + 0.45;
                    // the body on its way: nothing in between
                    AABB way = new AABB(s.x + 0.5, over + 0.02, s.z + 0.5, x + 0.5, over + (far > 1 ? 1.95 : 1.79), z + 0.5).inflate(0.29, 0, 0.29);
                    if (!level.noCollision(way)) {
                        if (far == 1) continue;
                        break;
                    }
                    if (to == null) to = land(x, z, y + 0.1);
                    if (to == null) {
                        if (!bottomless(x, z, y)) continue;
                        if (voids.add(BlockPos.asLong(x, 0, z)) && voids.size() <= 3) out.add("ins Leere bei " + rel(x, y, z));
                        continue;
                    }
                    add(to, me);
                }
            }
        }

        private String rel(double x, double y, double z) {
            return (int) Math.floor(x) + " " + (int) Math.floor(y) + " " + (int) Math.floor(z);
        }

        private void report() {
            // who gets back: from the start against the ways walked
            List<List<Integer>> back = new ArrayList<>();
            for (int i = 0; i < spots.size(); i++) back.add(new ArrayList<>(4));
            for (int[] e : edges) back.get(e[1]).add(e[0]);
            boolean[] home = new boolean[spots.size()];
            Deque<Integer> q = new ArrayDeque<>();
            for (int i = 0; i < Math.min(from.size(), spots.size()); i++) {
                home[i] = true;
                q.add(i);
            }
            while (!q.isEmpty()) for (int b : back.get(q.poll())) if (!home[b]) {
                home[b] = true;
                q.add(b);
            }
            int lost = 0, x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = x0, z1 = x1;
            StringBuilder csv = new StringBuilder("x,y,z,back\n");
            Map<String, int[]> traps = new LinkedHashMap<>();
            for (int i = 0; i < spots.size(); i++) {
                Spot s = spots.get(i);
                x0 = Math.min(x0, s.x);
                x1 = Math.max(x1, s.x);
                z0 = Math.min(z0, s.z);
                z1 = Math.max(z1, s.z);
                csv.append(s.x).append(',').append(s.y()).append(',').append(s.z).append(',').append(home[i] ? 1 : 0).append('\n');
                if (!home[i]) {
                    lost++;
                    traps.computeIfAbsent((s.x >> 3) + " " + (s.z >> 3) + " " + (s.feet >> 6), k -> new int[] {s.x, (int) s.y(), s.z, 0})[3]++;
                }
            }
            write("reach-" + id + ".csv", csv);
            StringBuilder b = new StringBuilder(id + ": " + spots.size() + " Plätze, x " + x0 + " bis " + x1 + ", z " + z0 + " bis " + z1 + "; " + far + " außerhalb der Box; " + lost + " ohne Rückweg");
            for (String o : out) b.append("\n  ").append(o);
            traps.values().stream().sorted((p, r) -> r[3] - p[3]).limit(6).forEach(t -> b.append("\n  ohne Rückweg: ").append(t[3]).append(" Plätze um ").append(t[0]).append(' ').append(t[1]).append(' ').append(t[2]));
            say(b.toString());
        }
    }
}
