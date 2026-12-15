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
    }

    /** Every five ticks: visits that began are set up, visits that ended are put back, the boxes are looked at. */
    static void tick(MinecraftServer server, Hunt hunt, long clock) {
        for (Hunt.Place p : hunt.places()) {
            String id = p.def.id();
            Hunt.Meeting m = p.meeting();
            boolean playing = m != null && m.together();
            Integer was = setUp.get(id);
            if (was != null && (!playing || m.number != was)) end(server, p);
            if (playing && !setUp.containsKey(id)) begin(server, p, m);
            if (playing) look(server, hunt, p, m, clock);
        }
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

    /** Ends every visit (the evening stops or is reset). */
    static void endAll(MinecraftServer server, Hunt hunt) {
        if (hunt != null) for (Hunt.Place p : hunt.places()) if (setUp.containsKey(p.def.id())) end(server, p);
        setUp.clear();
        puzzles.clear();
        holding.clear();
    }

    private static void begin(MinecraftServer server, Hunt.Place p, Hunt.Meeting m) {
        String id = p.def.id();
        setUp.put(id, m.number);
        puzzles.put(id, m.puzzle());
        holding.remove(id);
        run(server, p.def, m.puzzle().setup());
        if (m.riddle().type() == Type.ITEM) hide(server, p.def, m.puzzle());
    }

    private static void end(MinecraftServer server, Hunt.Place p) {
        String id = p.def.id();
        setUp.remove(id);
        holding.remove(id);
        Puzzle pz = puzzles.remove(id);
        if (pz == null) return;
        run(server, p.def, pz.reset());
        if (pz.riddle.type() == Type.ITEM) clean(server, p.def, pz);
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
                boolean all = true;
                for (JsonObject c : pz.conditions()) {
                    if (!holds(level, s, m, c)) {
                        all = false;
                        break;
                    }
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
                AABB area = area(s, c.getAsJsonArray("area"));
                // "B", "B|C" (a third counts as B), "any"
                String role = c.get("player").getAsString().toUpperCase(java.util.Locale.ROOT);
                for (Hunt.Runner r : m.members()) {
                    if (!role.equals("ANY") && role.indexOf((char) ('A' + Math.min(2, m.role(r.id)))) < 0) continue;
                    ServerPlayer p = level.getServer().getPlayerList().getPlayer(UUID.fromString(r.id));
                    if (p != null && p.level() == level && area.contains(p.position())) return true;
                }
                return false;
            }
            if (c.has("entity_item")) {
                AABB area = area(s, c.getAsJsonArray("area"));
                String id = c.get("entity_item").getAsString();
                int need = c.has("count") ? c.get("count").getAsInt() : 1, n = 0;
                for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, area)) if (matches(e.getItem(), id, null)) n += e.getItem().getCount();
                return n >= need;
            }
        } catch (RuntimeException e) {
            KronwerkeCore.LOGGER.debug("event: a condition of {} does not read: {}", s.id(), e.toString());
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

    private static BlockPos rel(EventData.Station s, JsonArray a) {
        return BlockPos.containing(s.origin().x() + a.get(0).getAsDouble(), s.origin().y() + a.get(1).getAsDouble(), s.origin().z() + a.get(2).getAsDouble());
    }

    private static AABB area(EventData.Station s, JsonArray a) {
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
