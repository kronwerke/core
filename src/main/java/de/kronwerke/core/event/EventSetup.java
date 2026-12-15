package de.kronwerke.core.event;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.EventData.Car;
import de.kronwerke.core.event.logic.EventData.CarShape;
import de.kronwerke.core.event.logic.EventData.Pos;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Building the evening in the game (/kw event station|lobby|car|scenery ..., docs/EVENT.md):
 * every car, door, anchor and origin is taken from where the admin stands or the block they
 * look at, and written into the event's files, which are read again at once. A car is
 * registered standing on the middle block of its floor, looking to its front; it is compared
 * with the first car registered, so a car built differently (or stood in wrongly) shows.
 */
final class EventSetup {
    private EventSetup() {
    }

    // ---- files ----

    private static Path stationFile(String id) {
        return EventMode.DIR.resolve("stations").resolve(id + ".json");
    }

    private static JsonObject read(Path f) throws Exception {
        return Files.isRegularFile(f) ? JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject() : new JsonObject();
    }

    private static void write(Path f, JsonObject o) throws Exception {
        Files.createDirectories(f.getParent());
        Files.writeString(f, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(o), StandardCharsets.UTF_8);
        EventMode.reload();
    }

    private interface Edit {
        String apply(JsonObject o, ServerPlayer p) throws Exception;
    }

    /** Reads a file, lets the edit change it (it returns the line to say, or throws why not) and writes it back. */
    private static int edit(CommandContext<CommandSourceStack> c, Path f, boolean mustExist, Edit e) {
        try {
            ServerPlayer p = c.getSource().getPlayerOrException();
            if (mustExist && !Files.isRegularFile(f)) return fail(c, "Gibt es nicht: " + EventMode.DIR.relativize(f) + ". Zuerst /kw event station add <id>.");
            JsonObject o = read(f);
            String said = e.apply(o, p);
            write(f, o);
            return ok(c, said);
        } catch (CommandSyntaxException x) {
            return fail(c, "Nur als Spieler im Spiel.");
        } catch (IllegalStateException x) {
            return fail(c, x.getMessage());
        } catch (Exception x) {
            return fail(c, "Konnte nicht schreiben: " + x.getMessage());
        }
    }

    private static String id(CommandContext<CommandSourceStack> c) {
        String id = StringArgumentType.getString(c, "id").toLowerCase(Locale.ROOT);
        if (!id.matches("[a-z0-9_]+")) throw new IllegalStateException("Namen haben kleine Buchstaben, Ziffern und _.");
        return id;
    }

    // ---- where the admin is ----

    /** The block the admin stands on. */
    static BlockPos floor(ServerPlayer p) {
        BlockPos feet = BlockPos.containing(p.getX(), p.getY() + 0.01, p.getZ());
        return p.level().getBlockState(feet).isAir() ? feet.below() : feet;
    }

    static Pos pos(ServerLevel level, BlockPos b) {
        return new Pos(level.dimension().location().toString(), b.getX(), b.getY(), b.getZ());
    }

    /** The car whose door the admin looks at (best the middle one, the entry): where it stands and which way, from the car's shape. */
    static Car carHere(ServerPlayer p) {
        CarShape shape = EventMode.hunt() == null ? CarShape.DEFAULT : EventMode.hunt().rules().car();
        Car c = EventTrains.carOfDoor(p.serverLevel(), looked(p), shape);
        if (c == null) throw new IllegalStateException("Schau auf eine Tür des Wagens (am besten die mittlere, den Einstieg).");
        return c;
    }

    /** The block the admin looks at, within eight blocks. */
    static BlockPos looked(ServerPlayer p) {
        Vec3 eye = p.getEyePosition();
        BlockHitResult hit = p.level().clip(new ClipContext(eye, eye.add(p.getLookAngle().scale(8)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        if (hit.getType() != HitResult.Type.BLOCK) throw new IllegalStateException("Schau auf einen Block (höchstens acht Blöcke weit).");
        return hit.getBlockPos();
    }

    private static JsonArray arr(BlockPos b) {
        JsonArray a = new JsonArray();
        a.add(b.getX());
        a.add(b.getY());
        a.add(b.getZ());
        return a;
    }

    /**
     * How the car differs from the first car registered (blocks of walls, floor, roof, windows; the
     * doors left out): a car registered off its middle or looking the wrong way shows as many.
     */
    static String compare(ServerLevel level, Car car) {
        EventData d = EventMode.hunt() == null ? null : EventMode.hunt().data();
        if (d == null) return "";
        Car first = d.trains().lobbyCars().isEmpty() ? null : d.trains().lobbyCars().get(0);
        if (first == null && !d.trains().cars().isEmpty()) first = d.trains().cars().get(0);
        if (first == null) for (EventData.Station s : d.stations()) if (s.car() != null && first == null) first = s.car();
        if (first == null || first.equals(car)) return " (der erste Wagen: die anderen werden mit ihm verglichen)";
        ServerLevel l1 = EventTrains.level(level.getServer(), first.anchor().dim());
        if (l1 == null) return "";
        CarShape shape = d.rules().car();
        List<BlockPos> a = EventTrains.shell(first, shape), b = EventTrains.shell(car, shape);
        int diff = 0, all = 0;
        for (int i = 0; i < a.size(); i++) {
            var sa = l1.getBlockState(a.get(i)).getBlock();
            var sb = level.getBlockState(b.get(i)).getBlock();
            if (sa instanceof net.minecraft.world.level.block.DoorBlock || sb instanceof net.minecraft.world.level.block.DoorBlock) continue;
            all++;
            if (sa != sb) diff++;
        }
        if (diff == 0) return " Gleich gebaut wie der erste Wagen.";
        return String.format(Locale.ROOT, " Achtung: %d von %d Blöcken anders als beim ersten Wagen%s.", diff, all,
                diff * 4 > all ? " (steht der Befehl auf dem mittleren Bodenblock, Blick nach vorn?)" : "");
    }

    // ---- stations ----

    static int stationOrigin(CommandContext<CommandSourceStack> c) {
        String id = id(c);
        return edit(c, stationFile(id), true, (o, p) -> {
            BlockPos b = floor(p);
            o.add("origin", arr(b));
            return "Station " + id + ": Ursprung " + b.toShortString() + " (dort ist ~ ~ ~ ihrer Befehle und Bedingungen).";
        });
    }

    static int stationCar(CommandContext<CommandSourceStack> c) {
        String id = id(c);
        return edit(c, stationFile(id), true, (o, p) -> {
            Car car = carHere(p);
            o.add("car", car.json());
            return "Station " + id + ": Wagen hier, Front nach " + EventData.FACINGS[car.facing()] + "." + compare(p.serverLevel(), car);
        });
    }

    /**
     * Puts the car structure (car_template) where a station's car stands, turned to its front,
     * for one station or all: what the puzzle drafts leave to the engine.
     */
    static int stationPlace(CommandContext<CommandSourceStack> c) {
        return stations(c, false);
    }

    /**
     * Builds one station or all: loads the box's chunks, runs its build function (build in the
     * station's file) from the box's origin, then puts its car there.
     */
    static int stationBuild(CommandContext<CommandSourceStack> c) {
        return stations(c, true);
    }

    private static int stations(CommandContext<CommandSourceStack> c, boolean build) {
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server.");
        String id;
        try {
            id = id(c);
        } catch (IllegalStateException e) {
            return fail(c, e.getMessage());
        }
        EventData d = EventMode.hunt().data();
        var server = c.getSource().getServer();
        int done = 0;
        // the cars that belong to no station, where they are registered
        List<Car> others = id.equals("lobby") ? d.trains().lobbyCars() : id.equals("cars") ? d.trains().cars() : null;
        if (others != null && !build) {
            for (Car car : others) {
                String err = placeCar(server, d, car);
                if (err != null) return fail(c, err);
                done++;
            }
            EventTrains.forgetDoors();
            return ok(c, done + " Wagen (" + d.rules().carTemplate() + ") gesetzt.");
        }
        for (EventData.Station s : d.stations()) {
            if (!id.equals("all") && !s.id().equals(id)) continue;
            if (build) {
                String fn = s.meta().build();
                ServerLevel level = EventTrains.level(server, s.origin().dim());
                if (level == null) return fail(c, "Die Dimension " + s.origin().dim() + " gibt es nicht.");
                if (fn.isEmpty()) {
                    line(c, "Station " + s.id() + " hat keine build-Funktion.");
                } else {
                    var rl = net.minecraft.resources.ResourceLocation.tryParse(fn);
                    if (rl == null || server.getFunctions().get(rl).isEmpty()) {
                        line(c, "Station " + s.id() + ": die Funktion " + fn + " gibt es nicht (nicht geladen?).");
                    } else {
                        BlockPos o = BlockPos.containing(s.origin().x(), s.origin().y(), s.origin().z());
                        int r = (int) Math.ceil(s.box() * 2) + 8;
                        for (int x = o.getX() - 8; x <= o.getX() + r; x += 16) for (int z = o.getZ() - 8; z <= o.getZ() + r; z += 16) level.getChunk(x >> 4, z >> 4);
                        var src = server.createCommandSourceStack().withLevel(level).withPosition(new Vec3(o.getX(), o.getY(), o.getZ())).withSuppressedOutput()
                                .withPermission(4);
                        server.getCommands().performPrefixedCommand(src, "function " + fn);
                    }
                }
            }
            String err = placeCar(server, d, s);
            if (err != null) line(c, "Station " + s.id() + ": " + err);
            else done++;
        }
        EventTrains.forgetDoors();
        if (done == 0 && !id.equals("all")) return fail(c, "Station " + id + " gibt es nicht oder ihr Wagen fehlt.");
        return ok(c, (build ? "Gebaut, " : "") + done + " Stationswagen (" + d.rules().carTemplate() + ") gesetzt.");
    }

    /** The car structure at a station's car; null when it stands, else what is missing. */
    static String placeCar(net.minecraft.server.MinecraftServer server, EventData d, EventData.Station s) {
        return s.car() == null ? "kein Wagen eingetragen" : placeCar(server, d, s.car());
    }

    private static String placeCar(net.minecraft.server.MinecraftServer server, EventData d, Car car) {
        ServerLevel level = EventTrains.level(server, car.anchor().dim());
        var rl = net.minecraft.resources.ResourceLocation.tryParse(d.rules().carTemplate());
        var t = level == null || rl == null ? java.util.Optional.<net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate>empty() : level.getStructureManager().get(rl);
        if (t.isEmpty()) return "die Struktur " + d.rules().carTemplate() + " oder die Dimension " + car.anchor().dim() + " gibt es nicht";
        CarShape shape = d.rules().car();
        // the structure lies along x with its front east; each quarter turn clockwise turns the front one step further
        int turns = Math.floorMod(car.facing() - 3, 4);
        int ax = shape.halfLength() + 1, az = shape.halfWidth() + 1;
        for (int i = 0; i < turns; i++) {
            int k = ax;
            ax = -az;
            az = k;
        }
        BlockPos origin = BlockPos.containing(car.anchor().x() - ax, car.anchor().y(), car.anchor().z() - az);
        var rot = net.minecraft.world.level.block.Rotation.values()[turns];
        for (int dx = -16; dx <= 16; dx += 16) for (int dz = -16; dz <= 16; dz += 16) level.getChunk(origin.offset(dx, 0, dz));
        t.get().placeInWorld(level, origin, origin, new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings().setRotation(rot), level.random, 2);
        return null;
    }

    static int stationDoor(CommandContext<CommandSourceStack> c, boolean clear) {
        String id = id(c);
        return edit(c, stationFile(id), true, (o, p) -> {
            if (clear) {
                o.add("doors", new JsonArray());
                return "Station " + id + ": keine Tür mehr.";
            }
            EventData.Door d = EventTrains.doorHere(p.serverLevel(), looked(p));
            JsonArray doors = o.get("doors") instanceof JsonArray a ? a : new JsonArray();
            for (JsonElement e : doors) if (e.getAsJsonObject().get("x").getAsDouble() == d.pos().x() && e.getAsJsonObject().get("y").getAsDouble() == d.pos().y()
                    && e.getAsJsonObject().get("z").getAsDouble() == d.pos().z()) throw new IllegalStateException("Dieser Block gehört schon zur Tür.");
            doors.add(d.json());
            o.add("doors", doors);
            return "Station " + id + ": Türblock " + doors.size() + " (" + d.block() + ").";
        });
    }

    static int stationAnchor(CommandContext<CommandSourceStack> c) {
        String id = id(c);
        String name = StringArgumentType.getString(c, "name").toLowerCase(Locale.ROOT);
        return edit(c, stationFile(id), true, (o, p) -> {
            BlockPos b = looked(p);
            JsonObject anchors = o.get("anchors") instanceof JsonObject a ? a : new JsonObject();
            JsonObject a = anchors.get(name) instanceof JsonObject x ? x : new JsonObject();
            a.add("pos", arr(b));
            if (!a.has("name")) {
                JsonObject t = new JsonObject();
                t.addProperty("de", name);
                t.addProperty("en", name);
                a.add("name", t);
            }
            anchors.add(name, a);
            o.add("anchors", anchors);
            return "Station " + id + ": Anker " + name + " auf " + p.level().getBlockState(b).getBlock().getName().getString() + " " + b.toShortString() + ".";
        });
    }

    static int stationCheck(CommandContext<CommandSourceStack> c) {
        String id;
        try {
            id = id(c);
        } catch (IllegalStateException e) {
            return fail(c, e.getMessage());
        }
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server.");
        EventMode.reload();
        EventData d = EventMode.hunt().data();
        if (id.equals("all")) {
            int good = 0;
            for (String pr : d.problems()) line(c, "  " + pr);
            for (EventData.Station s : d.stations()) good += check(c, d, s);
            return ok(c, good + " von " + d.stations().size() + " Stationen ohne Befund.");
        }
        EventData.Station s = d.station(id);
        for (String pr : d.problems()) if (pr.contains(id)) line(c, "  " + pr);
        if (s == null) return fail(c, "Station " + id + " ist nicht gelesen (siehe oben).");
        return check(c, d, s);
    }

    /** One station's check: 1 when nothing is missing. */
    private static int check(CommandContext<CommandSourceStack> c, EventData d, EventData.Station s) {
        String id = s.id();
        line(c, "Station " + id + " (" + de.kronwerke.core.village.logic.Texts.pick(s.name(), "de") + "): Ausstieg " + s.pos().x() + " " + s.pos().y() + " " + s.pos().z() + ", Ursprung " + (int) s.origin().x() + " " + (int) s.origin().y() + " "
                + (int) s.origin().z() + ", Box ±" + (int) s.box());
        ServerLevel level = c.getSource().getServer().overworld();
        if (s.car() != null) {
            ServerLevel l = EventTrains.level(c.getSource().getServer(), s.car().anchor().dim());
            if (l != null) level = l;
            line(c, "  Wagen: Front " + EventData.FACINGS[s.car().facing()] + "." + compare(level, s.car()));
        } else {
            line(c, "  Kein Wagen: /kw event station car " + id);
        }
        line(c, "  Tür: " + s.doors().size() + " Blöcke. Anker: " + String.join(", ", s.anchors().keySet()));
        for (int i = 0; i < s.riddles().size(); i++) {
            EventData.Riddle r = s.riddles().get(i);
            line(c, String.format(Locale.ROOT, "  Rätsel %d: %s, %d Teile, %d Varianten, %d Bedingungen%s", i + 1, r.type().name().toLowerCase(Locale.ROOT), r.pieces().size(),
                    r.variants().size(), r.conditions().size(), r.type() == EventData.Type.CONDITIONS ? ", halten " + r.hold() + " Ticks" : ""));
        }
        if (Math.abs(s.pos().x() - (d.trains().cars().isEmpty() ? s.pos().x() + 1000 : d.trains().cars().get(0).anchor().x())) < 300) line(c, "  Achtung: weniger als 300 Blöcke vom ersten Reisewagen.");
        // the functions it calls are loaded (a function with one bad line is not loaded at all)
        java.util.Set<String> fns = new java.util.TreeSet<>();
        if (!s.meta().build().isEmpty()) fns.add(s.meta().build());
        for (EventData.Riddle r : s.riddles()) {
            List<String> cmds = new java.util.ArrayList<>(r.setup());
            cmds.addAll(r.reset());
            cmds.addAll(r.onSolve());
            r.variants().forEach(v -> {
                cmds.addAll(v.setup());
                cmds.addAll(v.reset());
            });
            for (String cmd : cmds) {
                var m = java.util.regex.Pattern.compile("(?:^|run )function ([a-z0-9_.-]+:[a-z0-9_./-]+)").matcher(cmd);
                while (m.find()) fns.add(m.group(1));
            }
        }
        List<String> missing = new java.util.ArrayList<>();
        for (String f : fns) {
            var rl = net.minecraft.resources.ResourceLocation.tryParse(f);
            if (rl == null || c.getSource().getServer().getFunctions().get(rl).isEmpty()) missing.add(f);
        }
        line(c, "  Funktionen: " + fns.size() + (missing.isEmpty() ? ", alle geladen." : ", es fehlen " + String.join(", ", missing)));
        // the blocks the conditions look at are of the kind they name (the first variant's words)
        int blocks = 0, right = 0;
        ServerLevel sl = EventTrains.level(c.getSource().getServer(), s.origin().dim());
        for (EventData.Riddle r : s.riddles()) {
            if (sl == null) break;
            var pz = new de.kronwerke.core.event.logic.Puzzle(s, r, 2, new java.util.Random(0));
            for (JsonObject cond : pz.conditions()) {
                if (!cond.has("block") || !cond.has("is")) continue;
                blocks++;
                JsonArray a = cond.getAsJsonArray("block");
                BlockPos bp = BlockPos.containing(s.origin().x() + a.get(0).getAsDouble(), s.origin().y() + a.get(1).getAsDouble(), s.origin().z() + a.get(2).getAsDouble());
                var key = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(sl.getBlockState(bp).getBlock());
                if (key.toString().equals(cond.get("is").getAsString())) right++;
                else if (blocks - right <= 3) line(c, "  An " + bp.toShortString() + " steht " + key + ", erwartet " + cond.get("is").getAsString() + ".");
            }
        }
        if (blocks > 0) line(c, "  Blöcke der Bedingungen: " + right + " von " + blocks + " stehen.");
        // which conditions hold right now (the visit's own variant while one is there, else the first)
        if (sl != null && !s.riddles().isEmpty() && s.riddles().get(0).type() == EventData.Type.CONDITIONS) {
            var place = EventMode.hunt().place(s.id());
            var m = place == null ? null : place.meeting();
            var pz = m != null ? m.puzzle() : new de.kronwerke.core.event.logic.Puzzle(s, s.riddles().get(0), 2, new java.util.Random(0));
            int now = 0, all = 0;
            for (JsonObject cond : pz.conditions()) {
                all++;
                if (m != null ? EventPuzzles.holds(sl, s, m, cond) : !cond.has("player") && EventPuzzles.holds(sl, s, null, cond)) now++;
            }
            line(c, "  Jetzt erfüllt: " + now + " von " + all + " Bedingungen" + (m != null ? " (Besuch " + m.number + ")." : " (erste Variante)."));
        }
        return missing.isEmpty() && right == blocks ? 1 : 0;
    }

    /** Barrier walls round the box (32 x 32 from its origin, 8 below to 40 above), only where there is air. */
    static int stationWalls(CommandContext<CommandSourceStack> c) {
        String id;
        try {
            id = id(c);
        } catch (IllegalStateException e) {
            return fail(c, e.getMessage());
        }
        if (!EventMode.on() || EventMode.hunt().data().station(id) == null) return fail(c, "Station " + id + " gibt es nicht.");
        EventData.Station s = EventMode.hunt().data().station(id);
        ServerLevel level = EventTrains.level(c.getSource().getServer(), s.origin().dim());
        int x = (int) s.origin().x(), y = (int) s.origin().y(), z = (int) s.origin().z();
        List<String> fills = List.of(
                String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:barrier replace minecraft:air", x - 1, y - 8, z - 1, x + 32, y + 40, z - 1),
                String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:barrier replace minecraft:air", x - 1, y - 8, z + 32, x + 32, y + 40, z + 32),
                String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:barrier replace minecraft:air", x - 1, y - 8, z, x - 1, y + 40, z + 31),
                String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:barrier replace minecraft:air", x + 32, y - 8, z, x + 32, y + 40, z + 31));
        var src = c.getSource().getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        for (String f : fills) c.getSource().getServer().getCommands().performPrefixedCommand(src, f);
        return ok(c, "Station " + id + ": Barrieren um die Box (" + (x - 1) + " " + (z - 1) + " bis " + (x + 32) + " " + (z + 32) + ").");
    }

    // ---- the lobby ----

    private static Path trains() {
        return EventMode.DIR.resolve("trains.json");
    }

    static int lobbyHere(CommandContext<CommandSourceStack> c) {
        return edit(c, EventMode.DIR.resolve("event.json"), false, (o, p) -> {
            o.add("lobby", new Pos(p.level().dimension().location().toString(), Math.floor(p.getX()) + 0.5, Math.floor(p.getY()), Math.floor(p.getZ()) + 0.5).json());
            return "Die Lobby (wo alle stehen und wer wiederkommt landet) ist jetzt hier.";
        });
    }

    /** Where the slots of the lobby's cars are in lobby.nbt (car origins), and where its spawn is. */
    private static final int[][] SLOTS = {{4, 2, 23}, {18, 2, 23}, {32, 2, 23}, {46, 2, 23}};
    private static final double[] SPAWN = {31.5, 3, 3.5};

    /**
     * Builds the lobby from its structure (lobby_template, kwevent:lobby by default) so its spawn
     * is the lobby of event.json, puts the car (car_template) into each of its four slots and
     * registers them as the lobby's cars.
     */
    static int lobbyPlace(CommandContext<CommandSourceStack> c) {
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server.");
        EventData d = EventMode.hunt().data();
        Pos spawn = d.rules().lobby();
        if (spawn == null) return fail(c, "event.json hat keine Lobby (lobby). Erst /kw event lobby here oder die Datei.");
        ServerLevel level = EventTrains.level(c.getSource().getServer(), spawn.dim());
        if (level == null) return fail(c, "Die Dimension " + spawn.dim() + " gibt es nicht.");
        var lobby = net.minecraft.resources.ResourceLocation.tryParse(d.rules().lobbyTemplate());
        var car = net.minecraft.resources.ResourceLocation.tryParse(d.rules().carTemplate());
        var lt = lobby == null ? java.util.Optional.<net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate>empty() : level.getStructureManager().get(lobby);
        var ct = car == null ? java.util.Optional.<net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate>empty() : level.getStructureManager().get(car);
        if (lt.isEmpty() || ct.isEmpty()) return fail(c, "Die Strukturen " + d.rules().lobbyTemplate() + " und " + d.rules().carTemplate() + " müssen da sein (Datenpaket der Eventwelt).");
        BlockPos origin = BlockPos.containing(spawn.x() - SPAWN[0], spawn.y() - SPAWN[1], spawn.z() - SPAWN[2]);
        var size = lt.get().getSize();
        for (int x = origin.getX() >> 4; x <= (origin.getX() + size.getX()) >> 4; x++) {
            for (int z = origin.getZ() >> 4; z <= (origin.getZ() + size.getZ()) >> 4; z++) level.getChunk(x, z);
        }
        var settings = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings();
        lt.get().placeInWorld(level, origin, origin, settings, level.random, 2);
        JsonArray cars = new JsonArray();
        for (int[] slot : SLOTS) {
            BlockPos o = origin.offset(slot[0], slot[1], slot[2]);
            ct.get().placeInWorld(level, o, o, settings, level.random, 2);
            cars.add(new Car(new Pos(spawn.dim(), o.getX() + 6, o.getY(), o.getZ() + 3), 3).json());
        }
        try {
            JsonObject t = read(trains());
            t.remove("lobby_car");
            t.add("lobby_cars", cars);
            write(trains(), t);
        } catch (Exception e) {
            return fail(c, "Konnte nicht schreiben: " + e.getMessage());
        }
        return ok(c, "Lobby " + d.rules().lobbyTemplate() + " bei " + origin.toShortString() + " gebaut, " + cars.size() + " Wagen am Bahnsteig eingetragen.");
    }

    static int lobbyCar(CommandContext<CommandSourceStack> c, boolean clear) {
        return edit(c, trains(), false, (o, p) -> {
            if (clear) {
                o.remove("lobby_car");
                o.add("lobby_cars", new JsonArray());
                return "Die Lobby hat keine Wagen mehr.";
            }
            Car car = carHere(p);
            JsonArray cars = o.get("lobby_cars") instanceof JsonArray a ? a : new JsonArray();
            if (o.has("lobby_car")) {
                cars.add(o.get("lobby_car"));
                o.remove("lobby_car");
            }
            for (JsonElement e : cars) {
                JsonObject x = e.getAsJsonObject();
                if (x.get("x").getAsDouble() == car.anchor().x() && x.get("y").getAsDouble() == car.anchor().y() && x.get("z").getAsDouble() == car.anchor().z()) {
                    throw new IllegalStateException("Dieser Wagen ist schon da.");
                }
            }
            cars.add(car.json());
            o.add("lobby_cars", cars);
            return "Wagen " + cars.size() + " am Bahnsteig der Lobby, Front nach " + EventData.FACINGS[car.facing()] + "." + compare(p.serverLevel(), car);
        });
    }

    static int lobbyDoor(CommandContext<CommandSourceStack> c, boolean clear) {
        return edit(c, trains(), false, (o, p) -> {
            if (clear) {
                o.add("lobby_doors", new JsonArray());
                return "Der Lobbywagen hat keine Tür mehr.";
            }
            EventData.Door d = EventTrains.doorHere(p.serverLevel(), looked(p));
            JsonArray doors = o.get("lobby_doors") instanceof JsonArray a ? a : new JsonArray();
            doors.add(d.json());
            o.add("lobby_doors", doors);
            return "Lobbywagen: Türblock " + doors.size() + " (" + d.block() + ").";
        });
    }

    // ---- travel cars ----

    static int carAdd(CommandContext<CommandSourceStack> c) {
        return edit(c, trains(), false, (o, p) -> {
            Car car = carHere(p);
            JsonArray cars = o.get("cars") instanceof JsonArray a ? a : new JsonArray();
            for (JsonElement e : cars) {
                Pos other = new Pos(e.getAsJsonObject().has("dim") ? e.getAsJsonObject().get("dim").getAsString() : car.anchor().dim(), e.getAsJsonObject().get("x").getAsDouble(),
                        e.getAsJsonObject().get("y").getAsDouble(), e.getAsJsonObject().get("z").getAsDouble());
                if (other.distance(car.anchor()) < 100) throw new IllegalStateException("Weniger als 100 Blöcke von einem anderen Reisewagen.");
            }
            cars.add(car.json());
            o.add("cars", cars);
            return "Reisewagen " + cars.size() + " ist hier, Front nach " + EventData.FACINGS[car.facing()] + "." + compare(p.serverLevel(), car);
        });
    }

    /**
     * Places n more travel cars from a structure (the car of car.nbt, its minimum corner on the
     * grid) on the travel car yard of the event world, 100 blocks apart, and registers them.
     */
    static int carPlace(CommandContext<CommandSourceStack> c, int n, String template) {
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server.");
        EventData d = EventMode.hunt().data();
        if (template == null) template = d.rules().carTemplate();
        String dim = d.rules().lobby() != null ? d.rules().lobby().dim() : EventData.DEFAULT_DIM;
        ServerLevel level = EventTrains.level(c.getSource().getServer(), dim);
        if (level == null) return fail(c, "Die Dimension " + dim + " gibt es nicht.");
        var id = net.minecraft.resources.ResourceLocation.tryParse(template);
        var t = id == null ? java.util.Optional.<net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate>empty() : level.getStructureManager().get(id);
        if (t.isEmpty()) return fail(c, "Die Struktur " + template + " gibt es nicht (Datenpaket der Eventwelt?).");
        try {
            Path f = trains();
            JsonObject o = read(f);
            JsonArray cars = o.get("cars") instanceof JsonArray a ? a : new JsonArray();
            int placed = 0;
            for (int z = -600; z <= 600 && placed < n; z += 100) {
                for (int x = -1000; x <= -200 && placed < n; x += 100) {
                    Car car = new Car(new Pos(dim, x + 6, 100, z + 3), 3);
                    boolean taken = false;
                    for (JsonElement e : cars) {
                        JsonObject k = e.getAsJsonObject();
                        if (Math.abs(k.get("x").getAsDouble() - car.anchor().x()) < 50 && Math.abs(k.get("z").getAsDouble() - car.anchor().z()) < 50) taken = true;
                    }
                    if (taken) continue;
                    BlockPos origin = new BlockPos(x, 100, z);
                    level.getChunk(origin);
                    level.getChunk(origin.offset(12, 0, 6));
                    t.get().placeInWorld(level, origin, origin, new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings(), level.random, 2);
                    cars.add(car.json());
                    placed++;
                }
            }
            o.add("cars", cars);
            write(f, o);
            return ok(c, placed + " Reisewagen gesetzt, jetzt " + cars.size() + ".");
        } catch (Exception e) {
            return fail(c, "Konnte nicht schreiben: " + e.getMessage());
        }
    }

    static int carList(CommandContext<CommandSourceStack> c) {
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server.");
        List<Car> cars = EventMode.hunt().data().trains().cars();
        line(c, cars.size() + " Reisewagen, " + EventTrains.held() + " Chunks geladen gehalten.");
        for (int i = 0; i < cars.size(); i++) {
            Pos a = cars.get(i).anchor();
            line(c, String.format(Locale.ROOT, "  %d: %.0f %.0f %.0f, Front %s", i + 1, a.x(), a.y(), a.z(), EventData.FACINGS[cars.get(i).facing()]));
        }
        return 1;
    }

    static int carRemove(CommandContext<CommandSourceStack> c) {
        int n = IntegerArgumentType.getInteger(c, "n");
        return edit(c, trains(), true, (o, p) -> {
            JsonArray cars = o.get("cars") instanceof JsonArray a ? a : new JsonArray();
            if (n > cars.size()) throw new IllegalStateException("Es gibt nur " + cars.size() + " Reisewagen.");
            cars.remove(n - 1);
            return "Reisewagen " + n + " ist gestrichen, die anderen rücken nach.";
        });
    }

    // ---- scenery ----

    static int sceneryRefresh(CommandContext<CommandSourceStack> c) {
        List<String> said = EventScenery.fromWorld(c.getSource().getServer(), true);
        EventMode.reload();
        for (String s : said) line(c, s);
        return ok(c, "Landschaften aus der Welt gelesen: " + String.join(", ", EventScenery.ids()));
    }

    static int sceneryList(CommandContext<CommandSourceStack> c) {
        List<String> ids = EventScenery.ids();
        line(c, ids.isEmpty() ? "Keine Landschaft. /kw event scenery capture <id> auf einem Stück Land, Blick in Fahrtrichtung." : "Landschaften: " + String.join(", ", ids));
        return 1;
    }

    static int sceneryCapture(CommandContext<CommandSourceStack> c, int length, int width, int height, int depth) {
        try {
            ServerPlayer p = c.getSource().getPlayerOrException();
            String id = id(c);
            String why = EventScenery.capture(p.serverLevel(), floor(p), p.getDirection().get2DDataValue(), id, length, width, height, depth);
            if (why != null) return fail(c, why);
            EventMode.reload();
            return ok(c, String.format(Locale.ROOT, "Landschaft %s aufgenommen: %d lang, %d breit, %d hoch, %d tief, Gleis auf dem Block unter dir. Die Spiele holen sie sich.", id,
                    length, width, height, depth));
        } catch (CommandSyntaxException e) {
            return fail(c, "Nur als Spieler im Spiel.");
        } catch (IllegalStateException e) {
            return fail(c, e.getMessage());
        }
    }

    // ---- looking around ----

    /** /kw event tp lobby | car <n> as car1 | <station>: to the middle of that car (or the exit point). */
    static int tp(CommandContext<CommandSourceStack> c) {
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server.");
        try {
            ServerPlayer p = c.getSource().getPlayerOrException();
            String where = StringArgumentType.getString(c, "where").toLowerCase(Locale.ROOT);
            EventData d = EventMode.hunt().data();
            Car car = null;
            Pos fallback = null;
            if (where.equals("lobby")) {
                car = d.trains().lobbyCar();
                fallback = d.rules().lobby();
            } else if (where.matches("car[0-9]+")) {
                int n = Integer.parseInt(where.substring(3));
                if (n >= 1 && n <= d.trains().cars().size()) car = d.trains().cars().get(n - 1);
            } else if (d.station(where) != null) {
                car = d.station(where).car();
                fallback = d.station(where).pos();
            }
            if (car == null && fallback == null) return fail(c, "Wohin? lobby, car1, car2, ... oder eine Station.");
            if (car != null) {
                Vec3 v = EventTrains.world(car, 0, 1, 0);
                EventTrains.jump(p, car.anchor().dim(), v, car.facing() * 90f, 0, false);
            } else {
                EventTrains.jump(p, fallback.dim(), new Vec3(fallback.x(), fallback.y(), fallback.z()), p.getYRot(), p.getXRot(), false);
            }
            return 1;
        } catch (CommandSyntaxException e) {
            return fail(c, "Nur als Spieler im Spiel.");
        }
    }

    // ---- lines ----

    private static int ok(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> Component.literal(msg).withStyle(ChatFormatting.GREEN), true);
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendFailure(Component.literal(msg));
        return 0;
    }

    private static void line(CommandContext<CommandSourceStack> c, String msg) {
        c.getSource().sendSuccess(() -> Component.literal(msg), false);
    }
}
