package de.kronwerke.core.event;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.Text;
import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.EventData.Anchor;
import de.kronwerke.core.event.logic.EventData.Pos;
import de.kronwerke.core.event.logic.EventData.Type;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Puzzle;
import de.kronwerke.core.village.ItemSpecs;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * The puzzles in the boxes as the world has them (docs/EVENT.md): when a group is together at
 * its station, the visit's variant sets the box up (its commands, run from the box's origin)
 * and the item of an item puzzle is hidden; then the box is watched four times a second for
 * what solves it (plates down, the item at its target, the conditions holding long enough),
 * and buttons and target blocks are heard when used. When the visit ends, its commands put
 * the box back and the hunt's items are taken out of it again.
 */
public final class EventPuzzles {
    /** The visit each station is set up for: its meeting's number. */
    private static final Map<String, Integer> setUp = new HashMap<>();
    private static final Map<String, Puzzle> puzzles = new HashMap<>();
    /** Since which tick the conditions of a station hold. */
    private static final Map<String, Long> holding = new HashMap<>();
    private static boolean listening;

    private EventPuzzles() {
    }

    static void listen() {
        if (listening) return;
        listening = true;
        NeoForge.EVENT_BUS.addListener(EventPuzzles::used);
        NeoForge.EVENT_BUS.addListener(EventPuzzles::carDoor);
        NeoForge.EVENT_BUS.addListener(EventPuzzles::present);
        NeoForge.EVENT_BUS.addListener(EventPuzzles::deposit);
        NeoForge.EVENT_BUS.addListener(EventPuzzles::dig);
        NeoForge.EVENT_BUS.addListener(EventPuzzles::keep);
    }

    /** Every five ticks: visits that began are set up, visits that ended are put back, the boxes are looked at. */
    static void tick(MinecraftServer server, Hunt hunt, long clock) {
        for (Hunt.Place p : hunt.places()) {
            String id = p.def.id();
            Hunt.Meeting m = p.meeting();
            boolean playing = m != null && m.together();
            Integer was = setUp.get(id);
            // solved, but they are still in there: the box stays as it is (open gates, let down bridges) until they left
            if (was != null && !playing && somebody(hunt, p)) continue;
            if (was != null && (!playing || m.number != was)) end(server, p);
            // from the moment somebody is sent here the box is there as it is round a player, its entities too
            if (m != null) hold(server, p.def);
            if (playing && !setUp.containsKey(id) && ready(server, p.def)) begin(server, p, m);
            if (playing && setUp.containsKey(id)) look(server, hunt, p, m, clock);
            if (m == null && !setUp.containsKey(id) && !EventProof.at(id)) release(server, p.def);
        }
    }

    /** Whether somebody is at the station, or on the way to its train and not gone with it yet. */
    private static boolean somebody(Hunt hunt, Hunt.Place p) {
        for (Hunt.Runner r : hunt.runners()) {
            if (!r.online()) continue;
            if (r.at() == p || r.ride() != null && r.ride().boarding() && r.ride().fromId().equals(p.def.id())) return true;
        }
        return false;
    }

    // ---- the box held loaded ----

    private static final net.minecraft.server.level.TicketType<ChunkPos> BOX = net.minecraft.server.level.TicketType.create("kronwerke_station", java.util.Comparator.comparingLong(ChunkPos::toLong));
    /** Since which tick each station's box is held. */
    private static final Map<String, Integer> boxes = new HashMap<>();
    /** The box's entities are there within a second or two; after this many ticks it is set up without them rather than never. */
    private static final int PATIENCE = 400;

    private static List<ChunkPos> chunks(EventData.Station s) {
        List<ChunkPos> out = new java.util.ArrayList<>();
        int x0 = (int) Math.floor(Math.min(s.pos().x() - s.box(), s.origin().x())) >> 4, x1 = (int) Math.floor(s.pos().x() + s.box()) >> 4;
        int z0 = (int) Math.floor(Math.min(s.pos().z() - s.box(), s.origin().z())) >> 4, z1 = (int) Math.floor(s.pos().z() + s.box()) >> 4;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) out.add(new ChunkPos(x, z));
        return out;
    }

    /**
     * Keeps a station's box loaded and ticking. A group counts as together in the moment its train
     * arrives, before its players stand in the box: commands that look for an entity (the marker a
     * station's redstone logic runs at, the pictures over its levers) found none then. The marker
     * was summoned a second time, its values never set, and the riddle could not be won.
     */
    static void hold(MinecraftServer server, EventData.Station s) {
        if (boxes.containsKey(s.id())) return;
        ServerLevel level = EventTrains.level(server, s.origin().dim());
        if (level == null) return;
        boxes.put(s.id(), server.getTickCount());
        for (ChunkPos c : chunks(s)) level.getChunkSource().addRegionTicket(BOX, c, 2, c);
    }

    static void release(MinecraftServer server, EventData.Station s) {
        if (boxes.remove(s.id()) == null) return;
        ServerLevel level = EventTrains.level(server, s.origin().dim());
        if (level != null) for (ChunkPos c : chunks(s)) level.getChunkSource().removeRegionTicket(BOX, c, 2, c);
    }

    /** Whether the held box is there with its entities; says so once when it took too long. */
    static boolean ready(MinecraftServer server, EventData.Station s) {
        ServerLevel level = EventTrains.level(server, s.origin().dim());
        if (level == null) return true;
        boolean all = true;
        for (ChunkPos c : chunks(s)) all &= level.areEntitiesLoaded(c.toLong());
        if (!all && server.getTickCount() - boxes.getOrDefault(s.id(), server.getTickCount()) < PATIENCE) return false;
        if (!all) KronwerkeCore.LOGGER.warn("event: the box of station {} is not loaded after {} s, it is set up as it is", s.id(), PATIENCE / 20);
        single(level, s);
        return true;
    }

    /** Markers that were summoned twice (same place, same tags): one stays, or the station's logic runs twice a tick and undoes itself. */
    private static void single(ServerLevel level, EventData.Station s) {
        AABB box = new AABB(s.pos().x() - s.box(), s.pos().y() - s.box(), s.pos().z() - s.box(), s.pos().x() + s.box(), s.pos().y() + s.box(), s.pos().z() + s.box())
                .minmax(new AABB(BlockPos.containing(s.origin().x(), s.origin().y(), s.origin().z())));
        Set<String> there = new HashSet<>();
        int gone = 0;
        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.Marker.class, box.inflate(2))) {
            if (e.getTags().isEmpty() || there.add(e.blockPosition().toShortString() + new java.util.TreeSet<>(e.getTags()))) continue;
            e.discard();
            gone++;
        }
        if (gone > 0) KronwerkeCore.LOGGER.info("event: station {} had {} markers too many, they are gone", s.id(), gone);
    }

    /** The puzzle of the station was solved: its celebration (on_solve), once. */
    static void solved(MinecraftServer server, String station) {
        Puzzle pz = puzzles.get(station);
        Hunt hunt = EventMode.hunt();
        if (pz == null || hunt == null || hunt.place(station) == null) return;
        Integer number = setUp.get(station);
        if (number == null || !celebrated.add(station + "#" + number)) return;
        run(server, hunt.place(station).def, pz.onSolve());
    }

    private static final Set<String> celebrated = new HashSet<>();
    /** How many of a station's conditions hold right now, of how many (only riddles that show it). */
    private static final Map<String, int[]> progress = new HashMap<>();
    /** Conditions that could not be read, named once each: such a riddle is never won by itself. */
    private static final Set<String> unreadable = new HashSet<>();

    /** {how many hold, of how many} for the corner of the screen, or null. */
    /** Per station the lines of the riddle's texts whose condition holds ("line" of a condition): the book strikes them through. */
    private static final Map<String, Set<String>> doneLines = new HashMap<>();

    static Set<String> doneLines(String station) {
        return doneLines.getOrDefault(station, Set.of());
    }

    private static Set<String> linesDone(ServerLevel level, EventData.Station s, Hunt.Meeting m) {
        Set<String> out = new HashSet<>();
        for (JsonObject c : m.puzzle().conditions()) if (c.has("line") && holds(level, s, m, c)) out.add(c.get("line").getAsString());
        return out;
    }

    static int[] progress(String station) {
        return progress.get(station);
    }

    /** Ends every visit (the evening stops or is reset). */
    static void endAll(MinecraftServer server, Hunt hunt) {
        if (hunt != null) for (Hunt.Place p : hunt.places()) {
            if (setUp.containsKey(p.def.id())) end(server, p);
            release(server, p.def);
        }
        boxes.clear();
        setUp.clear();
        dug.clear();
        dugAt.clear();
        doneLines.clear();
        // the meetings are counted from the start again: without this a station solved before is not opened the next time
        celebrated.clear();
        puzzles.clear();
        holding.clear();
        progress.clear();
    }

    private static void begin(MinecraftServer server, Hunt.Place p, Hunt.Meeting m) {
        String id = p.def.id();
        setUp.put(id, m.number);
        celebrated.remove(id + "#" + m.number);
        puzzles.put(id, m.puzzle());
        holding.remove(id);
        progress.remove(id);
        forget(id);
        run(server, p.def, m.puzzle().setup());
        if (m.riddle().type() == Type.ITEM) hide(server, p.def, m.puzzle());
    }

    private static void end(MinecraftServer server, Hunt.Place p) {
        String id = p.def.id();
        setUp.remove(id);
        holding.remove(id);
        progress.remove(id);
        Puzzle pz = puzzles.remove(id);
        if (pz == null) return;
        run(server, p.def, pz.reset());
        forget(id);
        if (pz.riddle.type() == Type.ITEM) clean(server, p.def, pz);
        floor(server, p.def);
    }

    /** What the pair dropped does not lie there for the next one. */
    private static void floor(MinecraftServer server, EventData.Station s) {
        ServerLevel level = EventTrains.level(server, s.pos().dim());
        if (level == null) return;
        AABB box = new AABB(s.pos().x() - s.box(), s.pos().y() - s.box(), s.pos().z() - s.box(), s.pos().x() + s.box(), s.pos().y() + s.box(), s.pos().z() + s.box());
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, box.inflate(8))) e.discard();
    }

    /** Stations whose treasure was dug up in this visit. */
    private static final Set<String> dug = new HashSet<>();

    /** The presents of the station's riddle: the conditions do not name them themselves. */
    private static EventData.Gifts gifts(EventData.Station s) {
        for (EventData.Riddle r : s.riddles()) if (r.extra().gifts() != null) return r.extra().gifts();
        throw new IllegalStateException("no gifts");
    }

    static void forget(String station) {
        dug.remove(station);
        doneLines.remove(station);
        EventGifts.forget(station);
    }

    /** Runs commands from the box's origin: ~ ~ ~ is its origin block. */
    static void run(MinecraftServer server, EventData.Station s, List<String> commands) {
        if (commands.isEmpty()) return;
        ServerLevel level = EventTrains.level(server, s.origin().dim());
        if (level == null) return;
        CommandSourceStack src = server.createCommandSourceStack().withLevel(level).withPosition(new Vec3(s.origin().x(), s.origin().y(), s.origin().z()))
                .withPermission(4).withSuppressedOutput();
        // the box loaded first: a reset runs when the players have left, and a command in a chunk that is not loaded does nothing
        int x0 = (int) Math.floor(s.pos().x() - s.box()) >> 4, x1 = (int) Math.floor(s.pos().x() + s.box()) >> 4;
        int z0 = (int) Math.floor(s.pos().z() - s.box()) >> 4, z1 = (int) Math.floor(s.pos().z() + s.box()) >> 4;
        for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) level.getChunk(x, z);
        for (String c : commands) {
            try {
                // setblock with block data does nothing when the same block (state) is there already, so the
                // data (a present's contents, a banner's pattern, a lever's state) would stay as it was: clear first
                String[] t = c.strip().split(" +", 5);
                if (t.length == 5 && t[0].equals("setblock") && t[4].contains("{") && !t[4].endsWith(" keep") && !t[4].endsWith(" destroy"))
                    server.getCommands().performPrefixedCommand(src, "setblock " + t[1] + " " + t[2] + " " + t[3] + " minecraft:air");
                server.getCommands().performPrefixedCommand(src, c);
            } catch (RuntimeException e) {
                KronwerkeCore.LOGGER.warn("event: station {}: the command '{}' failed: {}", s.id(), c, e.toString());
            }
        }
    }

    // ---- the item ----

    private static ItemStack item(Puzzle pz) {
        ItemStack s = ItemSpecs.stack(pz.riddle.item());
        if (s == null) return null;
        return EventMode.marked(s, null);
    }

    /** The item goes into the hiding place drawn for this visit: into it where it holds items, else onto it. */
    private static void hide(MinecraftServer server, EventData.Station s, Puzzle pz) {
        Anchor a = s.anchor(pz.hidden);
        ItemStack stack = item(pz);
        if (a == null || stack == null) return;
        ServerLevel level = EventTrains.level(server, a.pos().dim());
        BlockPos pos = block(a.pos());
        IItemHandler h = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        if (h != null) {
            for (int i = 0; i < h.getSlots(); i++) {
                stack = h.insertItem(i, stack, false);
                if (stack.isEmpty()) return;
            }
        }
        ItemEntity e = new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, stack, 0, 0, 0);
        e.setUnlimitedLifetime();
        level.addFreshEntity(e);
    }

    /** The hunt's items out of the box again: from its containers and from its floor. */
    private static void clean(MinecraftServer server, EventData.Station s, Puzzle pz) {
        ServerLevel level = EventTrains.level(server, s.pos().dim());
        if (level == null) return;
        for (Anchor a : s.anchors().values()) {
            IItemHandler h = level.getCapability(Capabilities.ItemHandler.BLOCK, block(a.pos()), null);
            if (h == null) continue;
            for (int i = 0; i < h.getSlots(); i++) {
                if (EventMode.isMarked(h.getStackInSlot(i))) h.extractItem(i, 64, false);
            }
        }
        AABB box = new AABB(s.pos().x() - s.box(), s.pos().y() - s.box(), s.pos().z() - s.box(), s.pos().x() + s.box(), s.pos().y() + s.box(), s.pos().z() + s.box());
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, box, e -> EventMode.isMarked(e.getItem()))) e.discard();
    }

    // ---- looking at the box ----

    private static void look(MinecraftServer server, Hunt hunt, Hunt.Place p, Hunt.Meeting m, long clock) {
        Puzzle pz = m.puzzle();
        EventData.Station s = p.def;
        ServerLevel level = EventTrains.level(server, s.pos().dim());
        if (level == null) return;
        switch (pz.riddle.type()) {
            case PLATES -> {
                Set<String> down = new HashSet<>();
                for (String id : pz.chosen()) {
                    Anchor a = s.anchor(id);
                    if (a != null && powered(level.getBlockState(block(a.pos())))) down.add(id);
                }
                if (hunt.plates(s.id(), down, clock)) EventMode.notesNow();
            }
            case ITEM -> {
                Anchor t = s.anchor(pz.riddle.target());
                if (t != null && holds(level, block(t.pos()), null, 1, true)) {
                    if (hunt.delivered(s.id(), clock)) EventMode.notesNow();
                }
            }
            case CONDITIONS -> {
                EventGifts.look(level, s, m);
                int[] n = count(level, s, m);
                boolean all = n[0] == n[1];
                if (pz.riddle.extra().progress() && !java.util.Arrays.equals(n, progress.put(s.id(), n))) EventMode.dirty(m);
                Set<String> lines = linesDone(level, s, m);
                if (!lines.equals(doneLines(s.id()))) {
                    doneLines.put(s.id(), lines);
                    EventMode.dirty(m);
                }
                long now = server.getTickCount();
                if (!all) {
                    holding.remove(s.id());
                    return;
                }
                long since = holding.computeIfAbsent(s.id(), k -> now);
                if (now - since >= pz.riddle.hold() && hunt.held(s.id(), clock)) EventMode.notesNow();
            }
            default -> {
            }
        }
    }

    /** How many of the visit's conditions hold right now, and how many there are. */
    private static int[] count(ServerLevel level, EventData.Station s, Hunt.Meeting m) {
        int n = 0, all = 0;
        for (JsonObject c : m.puzzle().conditions()) {
            all++;
            if (holds(level, s, m, c)) n++;
        }
        return new int[] {n, all};
    }

    /** A player says they are done: looked at on the spot. Solves the riddle when everything holds; else how much does. */
    static int[] checkNow(MinecraftServer server, Hunt hunt, Hunt.Meeting m, long clock) {
        EventData.Station s = m.place().def;
        ServerLevel level = EventTrains.level(server, s.origin().dim());
        if (level == null) return new int[] {0, 1};
        int[] n = count(level, s, m);
        if (n[0] == n[1]) hunt.held(s.id(), clock);
        return n;
    }

    private static boolean powered(BlockState st) {
        if (st.hasProperty(BlockStateProperties.POWERED)) return st.getValue(BlockStateProperties.POWERED);
        if (st.hasProperty(BlockStateProperties.POWER)) return st.getValue(BlockStateProperties.POWER) > 0;
        return false;
    }

    /** One condition of the generic kind; positions count from the box's origin. */
    static boolean holds(ServerLevel level, EventData.Station s, Hunt.Meeting m, JsonObject c) {
        try {
            if (c.has("block")) {
                BlockState st = level.getBlockState(rel(s, c.getAsJsonArray("block")));
                if (c.has("is") && !BuiltInRegistries.BLOCK.getKey(st.getBlock()).equals(ResourceLocation.parse(c.get("is").getAsString()))) return false;
                if (c.get("state") instanceof JsonObject want) {
                    for (var e : want.entrySet()) {
                        Property<?> prop = st.getBlock().getStateDefinition().getProperty(e.getKey());
                        if (prop == null || !value(st, prop).equals(e.getValue().getAsString())) return false;
                    }
                }
                return true;
            }
            if (c.has("signal")) {
                BlockPos pos = rel(s, c.getAsJsonArray("signal"));
                BlockState st = level.getBlockState(pos);
                int signal = level.getBestNeighborSignal(pos);
                if (st.hasProperty(BlockStateProperties.POWER)) signal = Math.max(signal, st.getValue(BlockStateProperties.POWER));
                return signal >= (c.has("min") ? c.get("min").getAsInt() : 1);
            }
            if (c.has("container")) {
                return holds(level, rel(s, c.getAsJsonArray("container")), c.get("item").getAsString(), c.has("count") ? c.get("count").getAsInt() : 1, false,
                        c.has("component") ? c.get("component").getAsString() : null);
            }
            if (c.has("player")) {
                // a little wider than the blocks named: who stands on the rim or on a step stands there
                AABB area = area(s, c.getAsJsonArray("area")).inflate(0.3, 0.6, 0.3);
                // "B", "B|C" (a third counts as B), "any"
                String role = c.get("player").getAsString().toUpperCase(java.util.Locale.ROOT);
                for (Hunt.Runner r : m.members()) {
                    if (!role.equals("ANY") && role.indexOf((char) ('A' + Math.min(2, m.role(r.id)))) < 0) continue;
                    ServerPlayer p = level.getServer().getPlayerList().getPlayer(UUID.fromString(r.id));
                    if (p != null && p.level() == level && area.contains(p.position())) return true;
                }
                return false;
            }
            if (c.has("gift")) return EventGifts.holds(level, s, gifts(s), c);
            if (c.has("dug")) return dug.contains(s.id());
            if (c.has("entity_item")) {
                AABB area = area(s, c.getAsJsonArray("area"));
                String id = c.get("entity_item").getAsString();
                int need = c.has("count") ? c.get("count").getAsInt() : 1, n = 0;
                for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, area)) if (matches(e.getItem(), id, null)) n += e.getItem().getCount();
                return n >= need;
            }
        } catch (RuntimeException e) {
            if (unreadable.add(s.id() + c)) KronwerkeCore.LOGGER.warn("event: a condition of station {} does not read, it never holds: {} ({})", s.id(), c, e.toString());
        }
        return false;
    }

    /**
     * Makes a station's conditions true in the world, as players would (for the test bots): the
     * blocks set to the kind and state named, the item put into the container or dropped in the
     * area, bots of the role moved into the area. Returns how many it could not make true (a
     * signal, a role played by a real player).
     */
    static int fulfil(ServerLevel level, EventData.Station s, Hunt.Meeting m, List<JsonObject> conditions, java.util.function.Predicate<UUID> bot) {
        int left = 0;
        for (JsonObject c : conditions) {
            try {
                if (c.has("block")) {
                    BlockPos pos = rel(s, c.getAsJsonArray("block"));
                    BlockState st = level.getBlockState(pos);
                    if (c.has("is")) {
                        var want = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(c.get("is").getAsString()));
                        if (st.getBlock() != want) st = want.defaultBlockState();
                    }
                    if (c.get("state") instanceof JsonObject props) {
                        for (var e : props.entrySet()) {
                            Property<?> prop = st.getBlock().getStateDefinition().getProperty(e.getKey());
                            if (prop != null) st = with(st, prop, e.getValue().getAsString());
                        }
                    }
                    level.setBlock(pos, st, 3);
                } else if (c.has("container")) {
                    BlockPos pos = rel(s, c.getAsJsonArray("container"));
                    ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(c.get("item").getAsString())), c.has("count") ? c.get("count").getAsInt() : 1);
                    IItemHandler h = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
                    if (h != null) {
                        stack = net.neoforged.neoforge.items.ItemHandlerHelper.insertItem(h, stack, false);
                    } else if (level.getBlockEntity(pos) instanceof Container ct) {
                        for (int i = 0; i < ct.getContainerSize() && !stack.isEmpty(); i++) {
                            if (ct.getItem(i).isEmpty()) {
                                ct.setItem(i, stack);
                                stack = ItemStack.EMPTY;
                            }
                        }
                    }
                    if (!stack.isEmpty()) left++;
                } else if (c.has("gift")) {
                    if (!EventGifts.fulfil(level, s, gifts(s), conditions, c)) left++;
                } else if (c.has("dug")) {
                    dug.add(s.id());
                } else if (c.has("entity_item")) {
                    Vec3 at = area(s, c.getAsJsonArray("area")).getCenter();
                    // a bot does not load the chunks round it the way a player does: kept loaded for a while (as a portal does)
                    BlockPos bp = BlockPos.containing(at);
                    level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.PORTAL, new net.minecraft.world.level.ChunkPos(bp), 3, bp);
                    level.getChunk(bp);
                    ItemEntity e = new ItemEntity(level, at.x, at.y, at.z,
                            new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(c.get("entity_item").getAsString())), c.has("count") ? c.get("count").getAsInt() : 1));
                    e.setDeltaMovement(Vec3.ZERO);
                    e.setPickUpDelay(32767);
                    level.addFreshEntity(e);
                } else if (c.has("player")) {
                    AABB area = area(s, c.getAsJsonArray("area"));
                    String role = c.get("player").getAsString().toUpperCase(java.util.Locale.ROOT);
                    boolean moved = false;
                    for (Hunt.Runner r : m.members()) {
                        if (!role.equals("ANY") && role.indexOf((char) ('A' + Math.min(2, m.role(r.id)))) < 0) continue;
                        if (!bot.test(UUID.fromString(r.id))) continue;
                        ServerPlayer p = level.getServer().getPlayerList().getPlayer(UUID.fromString(r.id));
                        if (p == null) continue;
                        Vec3 at = area.getCenter();
                        if (p.isPassenger()) p.stopRiding();
                        p.teleportTo(level, at.x, area.minY, at.z, p.getYRot(), p.getXRot());
                        moved = true;
                        break;
                    }
                    if (!moved) left++;
                } else {
                    left++;
                }
            } catch (RuntimeException e) {
                KronwerkeCore.LOGGER.warn("event: a condition of {} could not be made true: {}", s.id(), e.toString());
                left++;
            }
        }
        return left;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState st, Property<T> p, String v) {
        return p.getValue(v).map(x -> st.setValue(p, x)).orElse(st);
    }

    private static <T extends Comparable<T>> String value(BlockState st, Property<T> p) {
        return p.getName(st.getValue(p));
    }

    private static boolean holds(ServerLevel level, BlockPos pos, String item, int count, boolean marked) {
        return holds(level, pos, item, count, marked, null);
    }

    /** Whether the container at pos holds count of an item (or of the hunt's marked items, item null). */
    private static boolean holds(ServerLevel level, BlockPos pos, String item, int count, boolean marked, String component) {
        IItemHandler h = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        int n = 0;
        if (h != null) {
            for (int i = 0; i < h.getSlots(); i++) {
                ItemStack st = h.getStackInSlot(i);
                if (marked ? EventMode.isMarked(st) : matches(st, item, component)) n += st.getCount();
            }
        } else {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof Container ct) {
                for (int i = 0; i < ct.getContainerSize(); i++) {
                    ItemStack st = ct.getItem(i);
                    if (marked ? EventMode.isMarked(st) : matches(st, item, component)) n += st.getCount();
                }
            }
        }
        return n >= count;
    }

    private static boolean matches(ItemStack st, String id, String component) {
        if (st.isEmpty() || !BuiltInRegistries.ITEM.getKey(st.getItem()).equals(ResourceLocation.parse(id))) return false;
        return component == null || st.getComponentsPatch().toString().contains(component) || st.getHoverName().getString().equals(component);
    }

    static BlockPos rel(EventData.Station s, JsonArray a) {
        return BlockPos.containing(s.origin().x() + a.get(0).getAsDouble(), s.origin().y() + a.get(1).getAsDouble(), s.origin().z() + a.get(2).getAsDouble());
    }

    static AABB area(EventData.Station s, JsonArray a) {
        BlockPos p = rel(s, a.get(0).getAsJsonArray()), q = rel(s, a.get(1).getAsJsonArray());
        return new AABB(Math.min(p.getX(), q.getX()), Math.min(p.getY(), q.getY()), Math.min(p.getZ(), q.getZ()), Math.max(p.getX(), q.getX()) + 1,
                Math.max(p.getY(), q.getY()) + 1, Math.max(p.getZ(), q.getZ()) + 1);
    }

    static BlockPos block(Pos p) {
        return BlockPos.containing(p.x(), p.y(), p.z());
    }

    // ---- what players use ----

    /** A button or lever of a button puzzle, or the target block of an item puzzle with the item in hand. */
    private static void used(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.getHand() != InteractionHand.MAIN_HAND) return;
        Hunt hunt = EventMode.hunt();
        if (hunt == null || EventMode.stopped() || EventMode.paused()) return;
        Hunt.Runner r = hunt.runner(p.getUUID().toString());
        if (r == null || r.meeting() == null || !r.meeting().together()) return;
        Hunt.Meeting m = r.meeting();
        EventData.Station s = m.place().def;
        BlockPos pos = e.getPos();
        String dim = p.level().dimension().location().toString();
        for (Anchor a : s.anchors().values()) {
            if (!a.pos().dim().equals(dim) || !block(a.pos()).equals(pos)) continue;
            if (m.riddle().type() == Type.BUTTONS && m.riddle().buttons().contains(a.id())) {
                if (hunt.press(s.id(), a.id(), EventMode.clock())) EventMode.notesNow();
            }
            if (m.riddle().type() == Type.ITEM && a.id().equals(m.riddle().target()) && EventMode.isMarked(p.getMainHandItem())) {
                p.getMainHandItem().shrink(1);
                e.setCanceled(true);
                p.displayClientMessage(Component.literal("✔"), true);
                if (hunt.delivered(s.id(), EventMode.clock())) EventMode.notesNow();
            }
        }
    }

    /** The meeting whose riddle the player is at right now, or null. */
    private static Hunt.Meeting playing(ServerPlayer p) {
        Hunt hunt = EventMode.hunt();
        if (hunt == null || EventMode.stopped() || EventMode.paused()) return null;
        Hunt.Runner r = hunt.runner(p.getUUID().toString());
        return r == null || r.meeting() == null || !r.meeting().together() ? null : r.meeting();
    }

    /**
     * A present is unpacked by one right click: what is in it goes into the player's hands. Its
     * own screen (a slot, a button to wrap it up, a name, a note) opens only where packing is the
     * riddle (EventGifts); elsewhere it would look as if the names were one.
     */
    private static void present(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !EventMode.on() || EventMode.stopped() || !EventMode.participant(p)) return;
        BlockState st = p.level().getBlockState(e.getPos());
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(st.getBlock());
        if (!id.getNamespace().equals("supplementaries") || !(id.getPath().startsWith("present") || id.getPath().startsWith("trapped_present"))) return;
        Hunt.Meeting gm = playing(p);
        if (gm != null && gm.riddle().extra().gifts() != null && EventGifts.has(gm.riddle().extra().gifts(), gm.place().def, e.getPos())) {
            if (e.getHand() != InteractionHand.MAIN_HAND || EventGifts.click(p, gm.place().def, gm, e.getPos())) {
                e.setCanceled(true);
                e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
            } else {
                // an open one: its own screen, also with something in the hand
                e.setUseBlock(net.neoforged.neoforge.common.util.TriState.TRUE);
                e.setUseItem(net.neoforged.neoforge.common.util.TriState.FALSE);
            }
            return;
        }
        e.setCanceled(true);
        e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        if (e.getHand() != InteractionHand.MAIN_HAND || !(p.level().getBlockEntity(e.getPos()) instanceof Container box)) return;
        // only the presents of the player's own riddle are theirs to unpack, not the ones that decorate
        ItemStack inside = playing(p) == null ? ItemStack.EMPTY : box.removeItemNoUpdate(0);
        if (inside.isEmpty()) {
            p.displayClientMessage(Text.t("event.present.empty", "Dieses Geschenk ist leer."), true);
            return;
        }
        box.setChanged();
        for (Property<?> prop : st.getProperties()) if (prop.getName().equals("packed")) p.level().setBlock(e.getPos(), with(st, prop, "false"), 3);
        p.displayClientMessage(Text.t("event.present", "Ausgepackt: %s", inside.getHoverName().copy().withStyle(net.minecraft.ChatFormatting.GOLD)), true);
        p.playNotifySound(net.minecraft.sounds.SoundEvents.ITEM_PICKUP, net.minecraft.sounds.SoundSource.PLAYERS, 0.5f, 1.2f);
        if (!p.getInventory().add(inside)) p.drop(inside, false);
    }

    /** Ground a shovel goes into: snow, grass, earth, no rock and no wood. */
    private static boolean soft(ServerLevel level, BlockPos pos) {
        float hard = level.getBlockState(pos).getDestroySpeed(level, pos);
        return hard >= 0 && hard <= 1.2f && !level.getBlockState(pos).isAir();
    }

    /** Whether there is ground to dig everywhere the condition's treasure may be found. */
    static boolean diggable(ServerLevel level, EventData.Station s, JsonObject c) {
        AABB a = area(s, c.getAsJsonArray("dug"));
        for (int x = (int) a.minX; x < a.maxX; x++) {
            for (int z = (int) a.minZ; z < a.maxZ; z++) if (!soft(level, new BlockPos(x, (int) a.minY, z))) return false;
        }
        return true;
    }

    /**
     * Where presents are packed, the things are only handed on: a snowball thrown or a milk bucket
     * drunk by accident would be missing for good. The hunt's own book stays usable.
     */
    private static void keep(PlayerInteractEvent.RightClickItem e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || EventMode.isMarked(e.getItemStack())) return;
        Hunt.Meeting m = playing(p);
        if (m == null || m.riddle().extra().gifts() == null) return;
        e.setCanceled(true);
        e.setCancellationResult(net.minecraft.world.InteractionResult.FAIL);
        // the player's own game has already thrown or opened it
        p.containerMenu.sendAllDataToRemote();
    }

    /** Who dug last, and when they may again (server ticks): the whole clearing is not simply dug up. */
    private static final Map<UUID, Integer> dugAt = new HashMap<>();

    /** A right click on the ground with the riddle's shovel: the treasure is where its condition says, everywhere else there is nothing. */
    private static void dig(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Hunt.Meeting m = playing(p);
        if (m == null || m.riddle().extra().dig().isEmpty() || !matches(e.getItemStack(), m.riddle().extra().dig(), null)) return;
        e.setCanceled(true);
        e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        EventData.Station s = m.place().def;
        ServerLevel level = p.serverLevel();
        int now = level.getServer().getTickCount();
        if (now < dugAt.getOrDefault(p.getUUID(), 0)) return;
        BlockPos pos = e.getPos();
        if (!soft(level, pos) || dug.contains(s.id())) return;
        p.swing(InteractionHand.MAIN_HAND, true);
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.SHOVEL_FLATTEN, net.minecraft.sounds.SoundSource.BLOCKS, 1f, 0.8f);
        level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState()),
                pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 30, 0.3, 0.2, 0.3, 0.1);
        for (JsonObject c : m.puzzle().conditions()) {
            if (!c.has("dug")) continue;
            AABB area = area(s, c.getAsJsonArray("dug")).inflate(0.3, 2, 0.3);
            if (area.contains(Vec3.atCenterOf(pos))) {
                dug.add(s.id());
                return;
            }
        }
        dugAt.put(p.getUUID(), now + 60);
        p.displayClientMessage(Text.t("event.dig.nothing", "Hier ist nichts vergraben."), true);
    }

    /** A wanted item in hand and a right click on one of the riddle's blocks: it lies in the container, no screen opened. */
    private static void deposit(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Hunt.Meeting m = playing(p);
        if (m == null || m.riddle().extra().deposit().isEmpty()) return;
        EventData.Station s = m.place().def;
        if (!p.level().dimension().location().toString().equals(s.origin().dim())) return;
        boolean here = false;
        for (JsonArray a : m.riddle().extra().deposit()) here |= rel(s, a).equals(e.getPos());
        if (!here) return;
        e.setCanceled(true);
        e.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        ServerLevel level = p.serverLevel();
        ItemStack hand = p.getMainHandItem();
        boolean put = false, known = false;
        for (JsonObject c : m.puzzle().conditions()) {
            if (put || !c.has("container") || !matches(hand, c.get("item").getAsString(), null)) continue;
            known = true;
            if (holds(level, s, m, c)) continue;
            put = insert(level, rel(s, c.getAsJsonArray("container")), hand);
        }
        int[] n = count(level, s, m);
        if (put) p.playNotifySound(net.minecraft.sounds.SoundEvents.ITEM_PICKUP, net.minecraft.sounds.SoundSource.PLAYERS, 0.5f, 0.8f);
        p.displayClientMessage(put ? Text.t("event.deposit", "Richtig! %s von %s liegen drin.", n[0], n[1])
                : hand.isEmpty() ? Text.t("event.deposit.look", "%s von %s liegen drin. Nimm ein Geschenk in die Hand und klick noch einmal.", n[0], n[1])
                : known ? Text.t("event.deposit.twice", "Das liegt schon drin.")
                : Text.t("event.deposit.wrong", "%s hat sich niemand gewünscht.", hand.getHoverName()), true);
    }

    /** One of the stack into the container; false when it is full. */
    static boolean insert(ServerLevel level, BlockPos pos, ItemStack hand) {
        ItemStack one = hand.copyWithCount(1);
        IItemHandler h = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
        if (h == null || !net.neoforged.neoforge.items.ItemHandlerHelper.insertItem(h, one, false).isEmpty()) return false;
        hand.shrink(1);
        return true;
    }

    /** The doors of the cars are the hunt's: a player opens none by hand (into the void of a ride, or out of a car before the riddle is solved). */
    private static void carDoor(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || !EventMode.on() || !EventMode.participant(p)) return;
        Hunt hunt = EventMode.hunt();
        if (hunt == null) return;
        net.minecraft.world.level.block.state.BlockState st = p.level().getBlockState(e.getPos());
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
        if (!(st.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) && !id.contains("door")) return;
        String dim = p.level().dimension().location().toString();
        Vec3 at = Vec3.atCenterOf(e.getPos());
        EventData.CarShape shape = hunt.rules().car();
        List<EventData.Car> cars = new java.util.ArrayList<>(hunt.data().trains().cars());
        cars.addAll(hunt.data().trains().lobbyCars());
        for (EventData.Station s : hunt.data().stations()) if (s.car() != null) cars.add(s.car());
        for (EventData.Car c : cars) {
            if (c == null || !c.anchor().dim().equals(dim)) continue;
            double[] l = EventTrains.local(c, at);
            if (Math.abs(l[0]) <= shape.halfWidth() + 1.5 && Math.abs(l[2]) <= shape.halfLength() + 1.5 && l[1] >= -0.5 && l[1] < shape.height() + 2) {
                e.setCanceled(true);
                return;
            }
        }
    }
}
