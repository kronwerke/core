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
        for (String c : commands) {
            try {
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
}
