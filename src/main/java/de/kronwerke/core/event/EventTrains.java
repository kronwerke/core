package de.kronwerke.core.event;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.EventData.Car;
import de.kronwerke.core.event.logic.EventData.CarShape;
import de.kronwerke.core.event.logic.EventData.Door;
import de.kronwerke.core.event.logic.EventData.Pos;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The trains in the world: every car is built the same (docs/EVENT.md), so a player is moved
 * from one car to another by their place inside it, which way they look and how they move,
 * and does not notice the jump while the car "drives into a tunnel" (the game darkens the view
 * for a moment, event/EventNet.Tunnel). The cars' chunks are held loaded (never one that was
 * not generated), so the car one arrives in is there at once. The doors of the cars open and
 * close by setting their blocks.
 */
public final class EventTrains {
    /** Ticks between the dark coming and the jump: the game is dark by then. */
    static final int TUNNEL_DELAY = 7;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("kronwerke_train", Comparator.comparingLong(ChunkPos::toLong));
    private static final Set<Long> ticketed = new HashSet<>();
    private static String ticketDim = "";
    private static final Map<String, Boolean> doors = new HashMap<>();
    private static final List<Pending> pending = new ArrayList<>();

    private record Pending(UUID player, long at, Runnable move) {
    }

    private EventTrains() {
    }

    // ---- where in a car ----

    static ServerLevel level(MinecraftServer server, String dim) {
        return server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dim)));
    }

    /** A place inside a car (across to the right, up from the floor block, along to the front) in the world. */
    static Vec3 world(Car c, double across, double up, double along) {
        double[] w = de.kronwerke.core.event.logic.CarMath.world(c, across, up, along);
        return new Vec3(w[0], w[1], w[2]);
    }

    /** A place in the world as across, up, along in the car. */
    static double[] local(Car c, Vec3 p) {
        return de.kronwerke.core.event.logic.CarMath.local(c, p.x, p.y, p.z);
    }

    /** Whether a player stands inside the car (on its floor, between its walls). */
    static boolean inside(Car c, CarShape shape, ServerPlayer p) {
        if (c == null || !p.level().dimension().location().toString().equals(c.anchor().dim())) return false;
        double[] l = local(c, p.position());
        return Math.abs(l[0]) <= shape.halfWidth() + 0.5 && Math.abs(l[2]) <= shape.halfLength() + 0.5 && l[1] >= 0.5 && l[1] < shape.height() + 1.2;
    }

    /** The blocks a car is built of, from its floor to its roof and wall to wall. */
    static List<BlockPos> shell(Car c, CarShape shape) {
        List<BlockPos> out = new ArrayList<>();
        for (int a = -shape.halfWidth() - 1; a <= shape.halfWidth() + 1; a++) {
            for (int l = -shape.halfLength() - 1; l <= shape.halfLength() + 1; l++) {
                for (int u = 0; u <= shape.height() + 1; u++) out.add(BlockPos.containing(world(c, a, u + 0.5, l)));
            }
        }
        return out;
    }

    // ---- moving players ----

    /**
     * Moves a player from one car to the same place in another, darkened: from null (or a car
     * the player is not in) to the middle of the target; to null leaves them where they are;
     * fallback is where they go when there is no target car (a station's exit point).
     */
    /** Places in a car (across, along) for players who come without a place of their own, the middle first. */
    private static final int[][] SPOTS = {{0, 0}, {0, -3}, {0, 3}, {-1, 0}, {1, 0}, {-1, -3}, {1, 3}, {1, -3}, {-1, 3}};
    private static final Map<String, Integer> spread = new HashMap<>();

    static void move(ServerPlayer p, Car from, Car to, CarShape shape, Pos fallback) {
        tunnel(p);
        UUID id = p.getUUID();
        long at = p.server.getTickCount() + (p.connection != null && p.connection.hasChannel(EventNet.Tunnel.TYPE) ? TUNNEL_DELAY : 0);
        boolean in = from != null && inside(from, shape, p);
        pending.add(new Pending(id, at, () -> {
            ServerPlayer now = p.server.getPlayerList().getPlayer(id);
            if (now == null) return;
            if (to == null) {
                if (fallback != null) jump(now, fallback.dim(), new Vec3(fallback.x(), fallback.y(), fallback.z()), now.getYRot(), now.getXRot(), false);
                return;
            }
            // the place inside a car is taken where the player stands at the moment of the jump, not of the tunnel
            boolean still = in && inside(from, shape, now);
            Vec3 target;
            float yaw = now.getYRot();
            if (still) {
                double[] l = local(from, now.position());
                target = world(to, l[0], l[1], l[2]);
                yaw += (to.facing() - from.facing()) * 90f;
            } else {
                // not standing in the car it came from (forced aboard, or no car): a free place in the target, so two never share one
                int[] spot = SPOTS[Math.floorMod(spread.merge(to.anchor().toString(), 1, Integer::sum) - 1, SPOTS.length)];
                target = world(to, spot[0], 1.0, spot[1]);
            }
            jump(now, to.anchor().dim(), target, yaw, now.getXRot(), still);
        }));
    }

    /** Darkens the player's view for a moment, with the rumble of a tunnel. */
    static void tunnel(ServerPlayer p) {
        if (p.connection != null && p.connection.hasChannel(EventNet.Tunnel.TYPE)) PacketDistributor.sendToPlayer(p, new EventNet.Tunnel(TUNNEL_DELAY));
        p.playNotifySound(SoundEvents.MINECART_RIDING, SoundSource.AMBIENT, 0.3f, 0.55f);
        // whoever follows the player with the camera goes through the same tunnel
        for (ServerPlayer c : EventCast.following(p)) {
            if (c.connection.hasChannel(EventNet.Tunnel.TYPE)) PacketDistributor.sendToPlayer(c, new EventNet.Tunnel(TUNNEL_DELAY));
            c.playNotifySound(SoundEvents.MINECART_RIDING, SoundSource.AMBIENT, 0.3f, 0.55f);
        }
    }

    /** The jump itself: within a dimension relative to where the game has the player, so its look and its motion go on unbroken. */
    static void jump(ServerPlayer p, String dim, Vec3 to, float yaw, float pitch, boolean seamless) {
        ServerLevel level = level(p.server, dim);
        if (level == null) return;
        p.fallDistance = 0;
        // whoever sits (a bench, a chair, a sledge) stays with the seat otherwise: the game puts a rider back onto it every tick
        if (p.isPassenger()) p.stopRiding();
        if (p.level() == level && p.connection != null) {
            if (seamless) {
                p.connection.teleport(to.x, to.y, to.z, yaw, pitch, EnumSet.of(RelativeMovement.X, RelativeMovement.Y, RelativeMovement.Z, RelativeMovement.Y_ROT,
                        RelativeMovement.X_ROT));
            } else {
                p.connection.teleport(to.x, to.y, to.z, yaw, pitch, EnumSet.of(RelativeMovement.Y_ROT, RelativeMovement.X_ROT));
            }
        } else {
            p.teleportTo(level, to.x, to.y, to.z, yaw, pitch);
        }
    }

    /** What waits for its moment (the jump after the tunnel), every tick. */
    static void tick(MinecraftServer server) {
        if (pending.isEmpty()) return;
        long now = server.getTickCount();
        for (Iterator<Pending> it = pending.iterator(); it.hasNext(); ) {
            Pending p = it.next();
            if (p.at > now) continue;
            it.remove();
            try {
                p.move.run();
            } catch (RuntimeException e) {
                KronwerkeCore.LOGGER.warn("event: a train could not move {}: {}", p.player, e.toString());
            }
        }
    }

    /** How many closed doors of the car a body could walk through. */
    static int hollow(MinecraftServer server, Car c, CarShape shape) {
        ServerLevel level = level(server, c.anchor().dim());
        if (level == null) return 0;
        int n = 0;
        for (BlockPos b : shell(c, shape)) {
            BlockState s = level.getBlockState(b);
            if (!(s.getBlock() instanceof DoorBlock) || s.getValue(BlockStateProperties.OPEN) || s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) != DoubleBlockHalf.LOWER) continue;
            Direction d = s.getValue(BlockStateProperties.HORIZONTAL_FACING);
            // a narrow body going straight through the middle of the doorway
            AABB body = new AABB(b.getX() + 0.45, b.getY() + 0.1, b.getZ() + 0.45, b.getX() + 0.55, b.getY() + 1.7, b.getZ() + 0.55)
                    .inflate(d.getStepX() == 0 ? 0 : 0.6, 0, d.getStepZ() == 0 ? 0 : 0.6);
            if (level.noCollision(body)) n++;
        }
        return n;
    }

    /** A car was placed anew: its doors are looked up and set again. */
    static void forgetDoors() {
        doors.clear();
        leaves.clear();
        ajar.clear();
    }

    static boolean moving(UUID id) {
        for (Pending p : pending) if (p.player.equals(id)) return true;
        return false;
    }

    static void clear() {
        pending.clear();
        doors.clear();
        leaves.clear();
        ajar.clear();
    }

    // ---- doors ----

    /** Opens or closes a car's door (key: "lobby" or the station); only a change is set. */
    static void door(MinecraftServer server, String key, List<Door> blocks, boolean open) {
        Boolean was = doors.get(key);
        if (was != null && was == open) return;
        for (Door d : blocks) {
            ServerLevel level = level(server, d.pos().dim());
            if (level == null) continue;
            BlockPos pos = BlockPos.containing(d.pos().x(), d.pos().y(), d.pos().z());
            if (!level.isLoaded(pos)) return;
            // a closing wall is not set over a player of the hunt standing in it (whoever runs the evening, the commentator among them, stands in no way)
            if (!open && !level.getEntitiesOfClass(ServerPlayer.class, new AABB(pos), EventMode::participant).isEmpty()) return;
        }
        doors.put(key, open);
        for (Door d : blocks) {
            ServerLevel level = level(server, d.pos().dim());
            BlockPos pos = BlockPos.containing(d.pos().x(), d.pos().y(), d.pos().z());
            BlockState now = level.getBlockState(pos);
            BlockState closed = parse(level, d.block());
            if (now.getBlock() instanceof DoorBlock && now.hasProperty(BlockStateProperties.OPEN)) {
                // set without the door's own sound (full volume for every door); one quieter sound for all of them below
                swing(level, pos, now, open);
                BlockPos twin = twin(level, pos, now);
                if (twin != null) swing(level, twin, level.getBlockState(twin), open);
            } else if (now.hasProperty(BlockStateProperties.OPEN) && (closed == null || closed.getBlock() == now.getBlock())) {
                level.setBlock(pos, now.setValue(BlockStateProperties.OPEN, open), 3);
            } else if (open) {
                if (closed == null || now.getBlock() == closed.getBlock()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            } else if (closed != null && now.isAir()) {
                level.setBlock(pos, closed, 3);
            }
        }
        if (!blocks.isEmpty()) {
            Pos p = blocks.get(0).pos();
            ServerLevel level = level(server, p.dim());
            if (level != null) level.playSound(null, p.x(), p.y(), p.z(), open ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 0.5f, 0.9f);
        }
    }

    static boolean open(String key) {
        return Boolean.TRUE.equals(doors.get(key));
    }

    /**
     * Opens or closes one door. A sliding door (Create, Steam 'n' Rails) has a second property,
     * "visible": without it a closed door is drawn by its block entity while it slides, and has
     * the collision of an open one. So an opening door loses it, as by hand, and a closed one
     * must get it back ({@link #seal}).
     */
    private static void swing(ServerLevel level, BlockPos pos, BlockState now, boolean open) {
        if (now.getValue(BlockStateProperties.OPEN) == open) return;
        BlockState to = now.setValue(BlockStateProperties.OPEN, open);
        var visible = visible(to);
        if (visible != null && open) to = to.setValue(visible, false);
        level.setBlock(pos, to, 10);
    }

    private static net.minecraft.world.level.block.state.properties.BooleanProperty visible(BlockState s) {
        if (!(s.getBlock() instanceof DoorBlock)) return null;
        for (var p : s.getProperties()) if (p instanceof net.minecraft.world.level.block.state.properties.BooleanProperty b && p.getName().equals("visible")) return b;
        return null;
    }

    /** The other leaf of a double door, unless it is a door of its own in the car (an exit beside the entry); null for a single one. */
    private static BlockPos twin(ServerLevel level, BlockPos pos, BlockState s) {
        Direction facing = s.getValue(BlockStateProperties.HORIZONTAL_FACING);
        var hinge = s.getValue(BlockStateProperties.DOOR_HINGE);
        BlockPos other = pos.relative(hinge == net.minecraft.world.level.block.state.properties.DoorHingeSide.LEFT ? facing.getClockWise() : facing.getCounterClockWise());
        BlockState o = level.getBlockState(other);
        if (!(o.getBlock() instanceof DoorBlock) || o.getValue(BlockStateProperties.HORIZONTAL_FACING) != facing || o.getValue(BlockStateProperties.DOOR_HINGE) == hinge) return null;
        return own.contains(other) ? null : other;
    }

    /** The doors the cars' shape names, each opened for itself. */
    private static final java.util.Set<BlockPos> own = new java.util.HashSet<>();
    /** Every door of a car (also those nobody uses), found once its chunks are loaded. */
    private static final Map<Car, List<BlockPos>> leaves = new HashMap<>();
    /** Closed doors that had no collision a second ago: those still sliding shut get their time. */
    private static final java.util.Set<BlockPos> ajar = new java.util.HashSet<>();

    /**
     * Makes every closed door of every car solid, once a second. A door that was placed from a
     * structure, or whose chunk was unloaded while it slid, stays closed to the eye and open to
     * the body for good: its block entity only makes it solid again when it sees it slide shut.
     */
    static void seal(MinecraftServer server, EventData d) {
        CarShape shape = d.rules().car();
        List<Car> cars = new ArrayList<>(d.trains().lobbyCars());
        cars.addAll(d.trains().cars());
        for (EventData.Station s : d.stations()) if (s.car() != null) cars.add(s.car());
        java.util.Set<BlockPos> sliding = new java.util.HashSet<>();
        own.clear();
        for (Car c : cars) {
            own.add(doorBlock(c, shape, shape.entry()));
            for (int a : shape.exits()) own.add(doorBlock(c, shape, a));
            ServerLevel level = level(server, c.anchor().dim());
            if (level == null) continue;
            List<BlockPos> at = leaves.get(c);
            if (at == null) {
                List<BlockPos> shell = shell(c, shape);
                boolean loaded = true;
                for (BlockPos b : shell) loaded &= level.isLoaded(b);
                if (!loaded) continue;
                at = new ArrayList<>();
                for (BlockPos b : shell) if (level.getBlockState(b).getBlock() instanceof DoorBlock) at.add(b.immutable());
                leaves.put(c, at);
            }
            for (BlockPos b : at) {
                if (!level.isLoaded(b)) continue;
                BlockState s = level.getBlockState(b);
                var visible = visible(s);
                if (visible == null || s.getValue(BlockStateProperties.OPEN) || s.getValue(visible)) continue;
                if (ajar.contains(b)) level.setBlock(b, s.setValue(visible, true), 2 | 16);
                else sliding.add(b);
            }
        }
        ajar.clear();
        ajar.addAll(sliding);
    }

    static BlockState parse(ServerLevel level, String s) {
        if (s == null || s.isEmpty()) return null;
        try {
            return BlockStateParser.parseForBlock(level.holderLookup(Registries.BLOCK), s, false).blockState();
        } catch (Exception e) {
            return null;
        }
    }

    /** A door block as it is kept: the lower half of a door, and what stands there now. */
    static Door doorHere(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
            pos = pos.below();
            s = level.getBlockState(pos);
        }
        return new Door(new Pos(level.dimension().location().toString(), pos.getX(), pos.getY(), pos.getZ()), BlockStateParser.serialize(s));
    }

    // ---- the car's own doors ----

    /** The lower block of a door of the car, along so many blocks from its middle. */
    static BlockPos doorBlock(Car c, CarShape shape, int along) {
        int[] b = de.kronwerke.core.event.logic.CarMath.door(c, shape, along);
        return new BlockPos(b[0], b[1], b[2]);
    }

    static Door door(Car c, CarShape shape, int along) {
        BlockPos b = doorBlock(c, shape, along);
        return new Door(new Pos(c.anchor().dim(), b.getX(), b.getY(), b.getZ()), "");
    }

    /** The car whose door the admin looks at: its middle floor block and its front, worked out from the door and the car's shape. */
    static Car carOfDoor(ServerLevel level, BlockPos looked, CarShape shape) {
        BlockState s = level.getBlockState(looked);
        if (!(s.getBlock() instanceof DoorBlock)) return null;
        if (s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) looked = looked.below();
        Direction in = level.getBlockState(looked).getValue(BlockStateProperties.HORIZONTAL_FACING);
        String dim = level.dimension().location().toString();
        int front = in.getCounterClockWise().get2DDataValue();
        // which of the car's doors it is: the one for which all the car's doors stand where the shape has them
        List<Integer> alongs = new ArrayList<>();
        alongs.add(shape.entry());
        alongs.addAll(shape.exits());
        for (int at : alongs) {
            BlockPos mid = looked.below().relative(in, -shape.doorAcross()).relative(in.getCounterClockWise(), -at);
            Car c = new Car(new Pos(dim, mid.getX(), mid.getY(), mid.getZ()), front);
            boolean all = true;
            for (int a : alongs) if (!(level.getBlockState(doorBlock(c, shape, a)).getBlock() instanceof DoorBlock)) all = false;
            if (all) return c;
        }
        BlockPos mid = looked.below().relative(in, -shape.doorAcross());
        return new Car(new Pos(dim, mid.getX(), mid.getY(), mid.getZ()), front);
    }

    /** A name over a door inside the car (a text display), so each player sees which exit is theirs; text null takes it away. */
    static void label(MinecraftServer server, String key, Car c, CarShape shape, int along, String text) {
        ServerLevel level = level(server, c.anchor().dim());
        if (level == null) return;
        String tag = "kw_label_" + key.replaceAll("[^a-z0-9_]", "_");
        var src = server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        server.getCommands().performPrefixedCommand(src, "kill @e[type=minecraft:text_display,tag=" + tag + "]");
        if (text == null) return;
        Vec3 at = world(c, shape.doorAcross() + 0.6, shape.height() + 0.45, along);
        String json = net.minecraft.network.chat.Component.Serializer.toJson(net.minecraft.network.chat.Component.literal(text), level.registryAccess());
        server.getCommands().performPrefixedCommand(src, String.format(java.util.Locale.ROOT,
                "summon minecraft:text_display %.2f %.2f %.2f {Tags:[\"kw_label\",\"%s\"],billboard:\"center\",text:'%s',background:1325400064}", at.x, at.y, at.z, tag,
                json.replace("\\", "\\\\").replace("'", "\\'")));
    }

    // ---- chunks ----

    /**
     * Holds the chunks of every car loaded (not ticking), so the one a player arrives in is
     * there at once. A chunk that was never generated is left alone: loading it would make it.
     */
    /** Chunks of cars the last hold found ungenerated. */
    private static int missing, retries;
    private static long missingSince;

    /** Once a second: a hold that missed chunks is tried again after a minute (the chunks of a car just built are saved by then). */
    static void retry(MinecraftServer server, EventData data, long now) {
        if (missing == 0) {
            missingSince = now;
            return;
        }
        if (now - missingSince < 60_000 || retries >= 3) return;
        missingSince = now;
        retries++;
        server.saveEverything(true, false, false);
        hold(server, data, false);
    }

    static void hold(MinecraftServer server, EventData data) {
        hold(server, data, true);
    }

    private static void hold(MinecraftServer server, EventData data, boolean fresh) {
        if (fresh) retries = 0;
        missing = 0;
        release(server);
        List<Car> cars = new ArrayList<>(data.trains().cars());
        cars.addAll(data.trains().lobbyCars());
        for (EventData.Station s : data.stations()) if (s.car() != null) cars.add(s.car());
        CarShape shape = data.rules().car();
        for (Car c : cars) {
            ServerLevel level = level(server, c.anchor().dim());
            if (level == null) continue;
            Set<Long> chunks = new HashSet<>();
            for (int a : new int[] {-shape.halfWidth() - 2, shape.halfWidth() + 2}) {
                for (int l : new int[] {-shape.halfLength() - 2, 0, shape.halfLength() + 2}) chunks.add(new ChunkPos(BlockPos.containing(world(c, a, 1, l))).toLong());
            }
            for (long key : chunks) {
                ChunkPos cp = new ChunkPos(key);
                if (level.getChunkSource().getChunkNow(cp.x, cp.z) != null) {
                    ticket(level, cp);
                    continue;
                }
                level.getChunkSource().chunkMap.read(cp).thenAccept(tag -> server.execute(() -> {
                    boolean full = tag.isPresent() && ChunkSerializer.getChunkTypeFromTag(tag.get()) == net.minecraft.world.level.chunk.status.ChunkType.LEVELCHUNK;
                    if (full) {
                        ticket(level, cp);
                    } else {
                        // just built and not yet written is read as never made: looked at again a minute later
                        missing++;
                        KronwerkeCore.LOGGER.warn("event: the chunk {} of a train car is not generated (or not saved yet); it is not held loaded", cp);
                    }
                }));
            }
        }
    }

    private static void ticket(ServerLevel level, ChunkPos cp) {
        if (!ticketed.add(cp.toLong())) return;
        ticketDim = level.dimension().location().toString();
        level.getChunkSource().addRegionTicket(TICKET, cp, 0, cp);
    }

    static void release(MinecraftServer server) {
        if (!ticketed.isEmpty() && server != null) {
            ServerLevel level = level(server, ticketDim);
            if (level != null) for (long key : ticketed) level.getChunkSource().removeRegionTicket(TICKET, new ChunkPos(key), 0, new ChunkPos(key));
        }
        ticketed.clear();
    }

    static int held() {
        return ticketed.size();
    }
}
