package de.kronwerke.core.portal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.Text;
import net.minecraft.network.chat.Component;
import de.kronwerke.core.link.NetworkSync;
import de.kronwerke.core.link.Role;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.common.ClientboundTransferPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Moving players (and thrown items) between the servers of the network through the portal.
 * <p>
 * A player who stands in the portal for a moment is saved here and sent to the target as a
 * whole (the player file: inventory, ender chest, effects, every mod's attachments), the target
 * writes it as its own player file and says ready, and only then the client is told to connect
 * there (Minecraft's transfer packet). A side world only lets in players it expects this way.
 * <p>
 * main remembers who is away and where they left (in front of their portal). A side world sends
 * the player back home when they go through its portal, when they log out there, and every 30
 * seconds as a checkpoint, so main always has the newest state if the side world goes down.
 */
public final class Travel {
    private static final int CHARGE_TICKS = 50;

    private static MinecraftServer server;
    private static long tick;
    /** Players in a portal: since which tick, last tick seen. */
    private static final Map<UUID, long[]> inPortal = new HashMap<>();
    /** Departures waiting for the target's ready. */
    private static final Map<String, Departure> pending = new HashMap<>();
    /** Arrivals this server expects, by player, with the server they come from. */
    private static final Map<UUID, Arrival> expected = new HashMap<>();
    /** Who arrived lately (no portal for a few seconds) and from where, for the join message. */
    private static final Map<UUID, Arrival> arrived = new HashMap<>();
    /** Who is leaving through a move, and to where, for the leave message. */
    private static final Map<UUID, String> leaving = new HashMap<>();
    /** Who just left through a move and to where (the Arrival's "from"), for what runs after the logout. */
    private static final Map<UUID, Arrival> movedOut = new HashMap<>();
    /** Item sends waiting for delivery, to drop them again if nobody took them. */
    private static final Map<String, ItemSend> itemSends = new HashMap<>();
    private static final Set<UUID> evacuating = new HashSet<>();
    private static long evacuateUntil;

    record Departure(UUID player, String target, long until, JsonObject back, JsonObject arrive) {}

    record Arrival(String from, long until) {}

    record Parked(String from, JsonObject data, long deadline) {}

    /** main: the away state a handoff cleared, until the player is here (for a cancel). */
    record Undo(String where, AwayData.Back back, long until) {}

    private static final Map<UUID, Undo> undo = new HashMap<>();

    /** Tells the target of a move that did not happen to forget the arrival. */
    private static void cancelAt(String target, UUID player, String id) {
        JsonObject c = new JsonObject();
        c.addProperty("uuid", player.toString());
        c.addProperty("id", id);
        NetworkSync.send(target, "player.cancel", c, null);
    }

    /** A move to here was called off at the source: the player is still there. */
    private static void cancelled(String from, JsonObject d) {
        UUID id = UUID.fromString(str(d, "uuid"));
        if (server.getPlayerList().getPlayer(id) != null) return; // arrived after all
        Arrival a = expected.get(id);
        if (a != null && a.from().equals(from)) expected.remove(id);
        if (Role.main()) {
            Undo u = undo.remove(id);
            if (u != null) AwayData.get(server).leave(id, u.where(), u.back() == null ? null : backJson(u.back()));
        }
        KronwerkeCore.LOGGER.info("The move of {} from {} was called off", id, from);
    }

    private static JsonObject backJson(AwayData.Back b) {
        JsonObject o = new JsonObject();
        o.addProperty("dim", b.dim());
        o.addProperty("x", b.x());
        o.addProperty("y", b.y());
        o.addProperty("z", b.z());
        o.addProperty("yaw", b.yaw());
        return o;
    }

    /** Handoffs waiting for their chunks. */
    private static final List<Parked> parked = new ArrayList<>();

    record ItemSend(ResourceKey<Level> dim, double x, double y, double z, List<ItemStack> stacks, long until) {}

    private Travel() {
    }

    public static void init(MinecraftServer s) {
        server = s;
        pending.clear();
        expected.clear();
        pulls.clear();
        if (side()) HomeReports.start(s);
        if (side() && !Dimensions.dimensionServer()) Hub.ensure(s);
        if (Dimensions.dimensionServer()) {
            // nobody plays this server's overworld: keep no chunks of it loaded for nothing
            s.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_SPAWN_CHUNK_RADIUS).set(0, s);
        }
    }

    /**
     * Whether the player is between the snapshot that travels and the transfer: their hands,
     * inventory and menus are frozen meanwhile (TravelFreezeMixin), they take no damage and
     * pick nothing up, so nothing they do there can exist twice.
     */
    public static boolean frozen(ServerPlayer p) {
        return busy(p.getUUID()) || Crossing.held(p.getUUID());
    }

    /** A frozen player takes no damage: dying after the snapshot would drop what also travels. */
    public static void onFrozenDamage(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && frozen(p)) e.setCanceled(true);
    }

    /** A frozen player runs no command: /trash, a backpack command would act on what already travels. */
    public static void onFrozenCommand(net.neoforged.neoforge.event.CommandEvent e) {
        if (e.getParseResults().getContext().getSource().getEntity() instanceof ServerPlayer p && frozen(p)) {
            e.setCanceled(true);
            p.displayClientMessage(de.kronwerke.core.Text.t("travel.busy", "Du bist gerade unterwegs, gleich geht es weiter."), true);
        }
    }

    /** A frozen player picks nothing up: it would be lost with the transfer. */
    public static void onFrozenPickup(net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Pre e) {
        if (e.getPlayer() instanceof ServerPlayer p && frozen(p)) e.setCanPickup(net.neoforged.neoforge.common.util.TriState.FALSE);
    }

    /** Whether the player is on the way out already (waiting for the target, or leaving). */
    static boolean busy(UUID id) {
        if (leaving.containsKey(id)) return true;
        for (Departure d : pending.values()) if (d.player().equals(id)) return true;
        return false;
    }

    // ---- main: a login while a side world may still hold the newest state ----

    /** main: players whose side world was asked for its waiting report, and when. */
    private static final Map<UUID, Long> pulls = new HashMap<>();

    /**
     * main, on the login screen: a player main thinks is away on a side world that is up may
     * have a report on its way (main restarted, the report waits there). They wait a moment
     * while main asks for it, instead of playing with an older copy (review R3-01). After the
     * side world answered, or 20 seconds without an answer, they come in.
     */
    public static Component holdLogin(com.mojang.authlib.GameProfile profile) {
        if (!Role.main() || server == null) return null;
        UUID id = profile.getId();
        AwayData away = AwayData.get(server);
        String where = away.where(id);
        if (where == null) return null;
        NetworkSync.Peer peer = NetworkSync.peer(where);
        if (peer == null || !peer.bus()) return null; // that server is gone: main's copy is all there is
        long now = System.currentTimeMillis();
        for (var r : NetworkSync.remotePlayers()) {
            if (!r.uuid().equals(id)) continue;
            // the same account is playing on that server right now, with a second game: main
            // would let this one in with its older copy, and everything they carry would exist
            // twice (seen with two test clients on 12.11.2026). As on a single server, the
            // earlier connection goes; what it had comes home, then this login gets in.
            JsonObject k = new JsonObject();
            k.addProperty("uuid", id.toString());
            NetworkSync.send(where, "player.kick", k, null);
            pulls.remove(id);
            KronwerkeCore.LOGGER.info("{} logs in on main while playing on {}: that connection is closed", profile.getName(), where);
            return Text.t("travel.elsewhere", "Du spielst gerade noch in %s. Die Verbindung dort wird getrennt, versuch es in ein paar Sekunden noch einmal.", peer.label());
        }
        Long asked = pulls.get(id);
        if (asked != null && (asked < 0 || now - asked > 20_000)) return null; // answered, or no answer in time
        if (asked == null) {
            pulls.put(id, now);
            JsonObject d = new JsonObject();
            d.addProperty("uuid", id.toString());
            NetworkSync.send(where, "player.pull", d, null);
        }
        return Text.t("travel.pull", "Deine Daten kommen gerade noch aus %s. Versuch es in ein paar Sekunden noch einmal.", peer.label());
    }

    /** The side world has nothing waiting for the player: the next login goes through. */
    private static void pullAnswered(String from, UUID id) {
        if (pulls.containsKey(id)) pulls.put(id, -System.currentTimeMillis());
    }

    // ---- what others ask ----

    public static boolean expected(UUID id) {
        Arrival a = expected.get(id);
        return a != null && a.until() > System.currentTimeMillis();
    }

    public static String arrivedFrom(UUID id) {
        Arrival a = arrived.get(id);
        return a == null ? null : a.from();
    }

    public static String leavingTo(UUID id) {
        String to = leaving.get(id);
        if (to != null) return to;
        Arrival gone = movedOut.get(id);
        return gone == null ? null : gone.from();
    }

    /**
     * Whether the player's leaving (or coming) is a move inside the network: nobody is told
     * then, as nobody is told when someone changes the dimension on one server.
     */
    public static boolean quietLeave(UUID id) {
        String to = leavingTo(id);
        return to != null && NetworkSync.peer(to) != null;
    }

    public static boolean quietJoin(UUID id) {
        return expected(id);
    }

    // ---- the portal ----

    /** Every tick an entity touches the portal. */
    static void inside(Entity e, Level level, BlockPos pos) {
        if (e instanceof ServerPlayer p) {
            insidePlayer(p, pos);
        } else if (e instanceof ItemEntity item && item.isAlive()) {
            sendItem(item);
        }
    }

    // ---- the farm world's portal from any world ----

    private static final String ORIGIN = "kronwerke_origin";

    /** The world a server of that role is the farm world's portal target of: any world leads there. */
    private static NetworkSync.Peer farm() {
        return NetworkSync.peerByRole(de.kronwerke.core.config.KronwerkeConfig.PORTAL_TARGET.get());
    }

    private static boolean inFarm() {
        return Role.role().equals(de.kronwerke.core.config.KronwerkeConfig.PORTAL_TARGET.get());
    }

    /**
     * Where the portal takes this player. From the main world, the Nether or the End: into the
     * farm world. From the farm world: back to the server they came in from, to the portal they
     * used there (the farm world keeps that with the player), and to the main world when they
     * came in some other way or that server is down.
     */
    static NetworkSync.Peer portalFor(ServerPlayer p) {
        if (!inFarm()) return farm();
        CompoundTag o = p.getPersistentData().getCompound(ORIGIN);
        if (!o.isEmpty()) {
            NetworkSync.Peer origin = NetworkSync.peer(o.getString("server"));
            if (origin != null && origin.bus() && origin.running() && !origin.host().isEmpty()) return origin;
        }
        return NetworkSync.peerByRole("main");
    }

    /** Through the portal: with what each kind of trip needs to find the way back. */
    private static void throughPortal(ServerPlayer p, NetworkSync.Peer target, BlockPos portal) {
        if (Role.main()) {
            depart(p, target, portal == null ? here(p) : front(p, portal), null, null);
        } else if (!inFarm()) {
            // from the Nether or the End: the farm world notes where they came from
            JsonObject origin = portal == null ? here(p) : front(p, portal);
            origin.addProperty("server", Role.server());
            depart(p, target, null, null, origin);
        } else {
            CompoundTag o = p.getPersistentData().getCompound(ORIGIN);
            JsonObject arrive = null;
            if (!o.isEmpty() && target.name().equals(o.getString("server"))) {
                arrive = Crossing.exact(Crossing.key(o.getString("dim")), new net.minecraft.world.phys.Vec3(o.getDouble("x"), o.getDouble("y"), o.getDouble("z")), o.getFloat("yaw"));
            }
            p.getPersistentData().remove(ORIGIN);
            depart(p, target, null, arrive, null);
        }
    }

    private static JsonObject here(ServerPlayer p) {
        JsonObject b = new JsonObject();
        b.addProperty("dim", p.level().dimension().location().toString());
        b.addProperty("x", p.getX());
        b.addProperty("y", p.getY());
        b.addProperty("z", p.getZ());
        b.addProperty("yaw", p.getYRot());
        return b;
    }

    private static void insidePlayer(ServerPlayer p, BlockPos pos) {
        UUID id = p.getUUID();
        Arrival a = arrived.get(id);
        if (a != null && a.until() > System.currentTimeMillis()) return;
        if (p.isSpectator() || !p.isAlive() || leaving.containsKey(id)) return;
        if (p.isPassenger()) {
            if (!inPortal.containsKey(id)) {
                p.displayClientMessage(Text.t("portal.ride", "Steig erst ab: das Portal nimmt nur dich mit, kein Reittier und kein Boot.").withStyle(ChatFormatting.WHITE), true);
                inPortal.put(id, new long[] {tick + 100, tick + 100, pos.asLong()}); // quiet for five seconds
            }
            return;
        }
        for (Departure d : pending.values()) if (d.player().equals(id)) return;
        long[] t = inPortal.get(id);
        if (t == null) {
            NetworkSync.Peer target = portalFor(p);
            if (target == null || !target.bus() || !target.running() || target.host().isEmpty()) {
                p.displayClientMessage(Text.t("portal.closed", "Das Portal flackert: die andere Welt ist gerade nicht erreichbar.")
                        .withStyle(ChatFormatting.WHITE), true);
                inPortal.put(id, new long[] {tick + 100, tick + 100, pos.asLong()}); // quiet for five seconds
                return;
            }
            inPortal.put(id, new long[] {tick, tick, pos.asLong()});
            send(p, TravelPayload.CHARGE, target);
            // pets that follow the player stay on this side; better said before than missed after
            boolean pets = !p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.TamableAnimal.class, p.getBoundingBox().inflate(12),
                    pet -> p.getUUID().equals(pet.getOwnerUUID()) && !pet.isOrderedToSit()).isEmpty();
            if (pets) p.displayClientMessage(Text.t("portal.pets", "Deine Tiere bleiben hier, das Portal nimmt nur dich mit.").withStyle(ChatFormatting.GRAY), false);
            p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.8f, 0.6f);
        }
    }

    /** Whether any block the player stands in is the portal (checked every tick, as players only report moves now and then). */
    private static boolean inPortal(ServerPlayer p) {
        var box = p.getBoundingBox().deflate(0.05);
        for (BlockPos b : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            if (p.level().getBlockState(b).is(PortalBlocks.PORTAL.get())) return true;
        }
        return false;
    }

    /** Every tick: who is still in the portal charges on, who stepped out stops, who is done goes. */
    private static void charge() {
        for (var it = inPortal.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            long[] t = en.getValue();
            if (t[0] > tick) {
                if (t[1] < tick) it.remove(); // the quiet time after a failure is over
                continue;
            }
            ServerPlayer p = server.getPlayerList().getPlayer(en.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            // stepped out, or died in it: who is dead stays here and is not sent anywhere
            if (!inPortal(p) || !p.isAlive()) {
                send(p, TravelPayload.CANCEL, null);
                it.remove();
                continue;
            }
            int need = p.isCreative() ? 10 : CHARGE_TICKS;
            if (tick - t[0] >= need) {
                it.remove();
                NetworkSync.Peer target = portalFor(p);
                if (target != null) throughPortal(p, target, BlockPos.of(t[2]));
                else send(p, TravelPayload.CANCEL, null); // the other world went away meanwhile: the light must not stay on the screen
            }
        }
    }

    /**
     * Sends a player to the portal's other side without the portal (/kw move): from main to the
     * mining world, coming back where they stood; from a side world home. False when there is no
     * such server on the bus.
     */
    public static boolean move(ServerPlayer p) {
        NetworkSync.Peer target = portalFor(p);
        if (target == null || !target.bus() || !target.running()) return false;
        throughPortal(p, target, null);
        return true;
    }

    /**
     * Sends a player home from a side world to a place a layer of the shared network names (a
     * waystone on main, say): main puts them there instead of in front of their portal.
     */
    /** Moves a player to a named server of the network (a waystone there); false when it is not up. */
    /**
     * Whether the place a move names lies in a dimension the player has no stage for yet; the
     * player is told. A portal asks the lock itself before it gets here; a waystone, a
     * teleporter or anything else that names a place on another server is asked here.
     */
    public static boolean locked(ServerPlayer p, JsonObject arrive) {
        if (arrive == null || !arrive.has("dim")) return false;
        ResourceLocation dim = ResourceLocation.tryParse(arrive.get("dim").getAsString());
        return dim != null && de.kronwerke.core.lock.LockedDimensions.refuse(p, dim);
    }

    public static boolean moveTo(ServerPlayer p, String peer, JsonObject arrive) {
        NetworkSync.Peer target = NetworkSync.peer(peer);
        if (target == null || !target.bus() || !target.running() || peer.equals(Role.server())) return false;
        if (locked(p, arrive)) return false;
        JsonObject back = null;
        if (Role.main()) {
            // main remembers where they stood, for a way home that names no place (the mining world's portal)
            back = new JsonObject();
            back.addProperty("dim", p.level().dimension().location().toString());
            back.addProperty("x", p.getX());
            back.addProperty("y", p.getY());
            back.addProperty("z", p.getZ());
            back.addProperty("yaw", p.getYRot());
        }
        depart(p, target, back, arrive);
        return true;
    }

    public static boolean moveTo(ServerPlayer p, JsonObject arrive) {
        NetworkSync.Peer target = NetworkSync.portalTarget();
        if (Role.main() || target == null || !target.bus() || !target.running()) return false;
        if (locked(p, arrive)) return false;
        depart(p, target, null, arrive);
        return true;
    }

    /** Where a player who went through the portal at pos stands when they come back: in front of it. */
    static JsonObject back(ServerPlayer p, BlockPos pos) {
        return Role.main() ? front(p, pos) : null;
    }

    private static JsonObject front(ServerPlayer p, BlockPos pos) {
        var state = p.level().getBlockState(pos);
        Direction.Axis axis = state.hasProperty(MinePortalBlock.AXIS) ? state.getValue(MinePortalBlock.AXIS)
                : state.getOptionalValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_AXIS).orElse(Direction.Axis.X);
        double x = p.getX(), z = p.getZ();
        float yaw;
        if (axis == Direction.Axis.X) {
            boolean north = p.getZ() < pos.getZ() + 0.5;
            z = pos.getZ() + 0.5 + (north ? -1.4 : 1.4);
            yaw = north ? 180 : 0;
        } else {
            boolean west = p.getX() < pos.getX() + 0.5;
            x = pos.getX() + 0.5 + (west ? -1.4 : 1.4);
            yaw = west ? 90 : -90;
        }
        JsonObject b = new JsonObject();
        b.addProperty("dim", p.level().dimension().location().toString());
        b.addProperty("x", x);
        b.addProperty("y", p.getY());
        b.addProperty("z", z);
        b.addProperty("yaw", yaw);
        return b;
    }

    public static void onTick(ServerTickEvent.Post e) {
        tick++;
        if (server == null) return;
        long now = System.currentTimeMillis();
        charge();
        if (!parked.isEmpty()) {
            List<Parked> now_ = new ArrayList<>(parked);
            parked.clear();
            for (Parked pk : now_) {
                try {
                    handoff(pk.from(), pk.data(), pk.deadline());
                } catch (IOException | RuntimeException ex) {
                    KronwerkeCore.LOGGER.warn("player.handoff from {}: {}", pk.from(), ex.toString());
                }
            }
        }
        for (var it = pending.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            if (en.getValue().until() < now) {
                it.remove();
                Crossing.failed(en.getValue().player(), en.getValue().target(), en.getValue().arrive());
                cancelAt(en.getValue().target(), en.getValue().player(), en.getKey());
                ServerPlayer p = server.getPlayerList().getPlayer(en.getValue().player());
                if (p != null) {
                    send(p, TravelPayload.CANCEL, null);
                    p.displayClientMessage(Text.t("portal.failed", "Die Reise hat nicht geklappt, versuch es gleich noch einmal.").withStyle(ChatFormatting.RED), false);
                }
            }
        }
        expected.values().removeIf(a -> a.until() < now);
        undo.values().removeIf(u -> u.until() < now);
        arrived.values().removeIf(a -> a.until() < now);
        movedOut.values().removeIf(a -> a.until() < now);
        for (var it = itemSends.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            if (en.getValue().until() < now) {
                // nobody took them: they fall out of the portal again
                drop(en.getValue());
                it.remove();
            }
        }
        if (side() && tick % 600 == 0) checkpoints();
        if (side() && tick % 20 == 0) HomeReports.tick();
        if (tick % 40 == 0) checkUnderway();
        // an answer (negative: when it came) stays until the login it was for, at most ten minutes.
        // It used to be -1 and this line took it for an age-old question and removed it within
        // a second, so the next login asked again, was told to wait again, for good: two players
        // whose move to the Nether had failed could not get back onto main (12.11.2026).
        if (Role.main() && !pulls.isEmpty() && tick % 20 == 0) pulls.values().removeIf(t -> now - Math.abs(t) > (t < 0 ? 600_000 : 60_000));
        if (Role.role().equals(de.kronwerke.core.config.KronwerkeConfig.PORTAL_TARGET.get()) && tick % 100 == 0) tiefgraeber();
        Crossing.tick(server);
        if (!evacuating.isEmpty() || evacuateUntil > 0) {
            evacuating.removeIf(id -> server.getPlayerList().getPlayer(id) == null);
            if (evacuating.isEmpty() || now > evacuateUntil) {
                evacuating.clear();
                evacuateUntil = 0;
                NetworkSync.evacuated();
            }
        }
    }

    // ---- leaving ----

    /** Saves the player and hands them to the target; the move happens when the target is ready. */
    public static void depart(ServerPlayer p, NetworkSync.Peer target, JsonObject back) {
        depart(p, target, back, null);
    }

    static void depart(ServerPlayer p, NetworkSync.Peer target, JsonObject back, JsonObject arrive) {
        depart(p, target, back, arrive, null);
    }

    /** origin: for the farm world, the server and the place a player from the Nether or the End came from. */
    static void depart(ServerPlayer p, NetworkSync.Peer target, JsonObject back, JsonObject arrive, JsonObject origin) {
        p.stopRiding();
        // the snapshot is the player's last state here: what the cursor held goes back into
        // the inventory first, and from now on nothing in the inventory moves (frozen())
        if (p.containerMenu != p.inventoryMenu) p.closeContainer();
        p.stopUsingItem();
        CompoundTag tag = p.saveWithoutId(new CompoundTag());
        JsonObject data = new JsonObject();
        data.addProperty("uuid", p.getUUID().toString());
        data.addProperty("name", p.getGameProfile().getName());
        data.addProperty("nbt", encode(tag));
        if (target.role().equals(de.kronwerke.core.config.KronwerkeConfig.PORTAL_TARGET.get())) {
            // the quest book's task; before the advancements are packed, so it travels too
            var adv = server.getAdvancements().get(ResourceLocation.fromNamespaceAndPath("kronwerke", "minenwelt"));
            if (adv != null) p.getAdvancements().award(adv, "travel");
        }
        progress(p, data);
        de.kronwerke.core.goal.StageLink.pack(p, data);
        if (back != null) data.add("back", back);
        if (arrive != null) data.add("arrive", arrive);
        if (origin != null) data.add("origin", origin);
        JsonObject extra = de.kronwerke.core.share.Share.pack(p, Compat.collect(p));
        if (extra != null) data.add("extra", extra);
        String id = UUID.randomUUID().toString();
        pending.put(id, new Departure(p.getUUID(), target.name(), System.currentTimeMillis() + 12_000, back, arrive));
        NetworkSync.send(target.name(), "player.handoff", data, id);
        send(p, TravelPayload.GO, target);
    }

    private static void ready(String from, JsonObject d) {
        Departure dep = pending.remove(str(d, "id"));
        if (dep == null) {
            // too late: the player stayed here; the target must forget the arrival
            if (d.has("uuid")) cancelAt(from, UUID.fromString(str(d, "uuid")), str(d, "id"));
            return;
        }
        ServerPlayer p = server.getPlayerList().getPlayer(dep.player());
        NetworkSync.Peer target = NetworkSync.peer(dep.target());
        if (p == null || target == null) return;
        if (Role.main()) {
            AwayData.get(server).leave(p.getUUID(), dep.target(), dep.back());
            // main saves the player as they log out: in front of the portal, not in it
            JsonObject b = dep.back();
            if (b != null) p.teleportTo(p.serverLevel(), b.get("x").getAsDouble(), b.get("y").getAsDouble(), b.get("z").getAsDouble(), b.get("yaw").getAsFloat(), 0);
        }
        if (!Role.main() && !target.role().equals("main")) {
            // main keeps track of where everyone is: it was not part of this move
            NetworkSync.Peer main = NetworkSync.peerByRole("main");
            if (main != null) {
                JsonObject via = new JsonObject();
                via.addProperty("uuid", p.getUUID().toString());
                via.addProperty("to", dep.target());
                NetworkSync.send(main.name(), "player.via", via, null);
            }
        }
        leaving.put(p.getUUID(), dep.target());
        underway.put(p.getUUID(), new Underway(p.getGameProfile().getName(), target.label().isEmpty() ? target.name() : target.label(), System.currentTimeMillis()));
        KronwerkeCore.LOGGER.info("{} moves to {} ({}:{})", p.getGameProfile().getName(), dep.target(), target.host(), target.port());
        // a client inside the container (the camera, the test player) stays on loopback, where its login is allowed
        boolean local = p.connection.getRemoteAddress() instanceof java.net.InetSocketAddress ia && ia.getAddress() != null && ia.getAddress().isLoopbackAddress()
                && (de.kronwerke.core.camera.Camera.is(p) || de.kronwerke.core.camera.Camera.isTester(p.getGameProfile()));
        p.connection.send(new ClientboundTransferPacket(local ? "127.0.0.1" : target.host(), target.port()));
    }

    /** Players sent to another server, until that server lists them. */
    private record Underway(String name, String to, long since) {}

    private static final Map<UUID, Underway> underway = new HashMap<>();

    /**
     * main: a move that ends nowhere (the client could not connect to the other server) is
     * told to the team online after 30 seconds and logged, so nobody wonders where someone
     * went. Their next login on main brings them back as usual.
     */
    private static void checkUnderway() {
        if (underway.isEmpty()) return;
        java.util.Set<UUID> there = new java.util.HashSet<>();
        for (var r : NetworkSync.remotePlayers()) there.add(r.uuid());
        long now = System.currentTimeMillis();
        for (var it = underway.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (there.contains(e.getKey()) || server.getPlayerList().getPlayer(e.getKey()) != null) {
                it.remove();
                continue;
            }
            if (now - e.getValue().since() < 30_000) continue;
            it.remove();
            Underway u = e.getValue();
            KronwerkeCore.LOGGER.warn("{} was sent to {} 30 seconds ago and has not arrived there", u.name(), u.to());
            // they never got there, so main's copy is the newest there is: their login here goes
            // straight through instead of asking the other server first
            if (Role.main()) pulls.put(e.getKey(), -now);
            Component line = Text.t("travel.nowhere", "%s ist nach %s aufgebrochen, dort aber nicht angekommen. Beim nächsten Login kommt er wieder hier an.", u.name(), u.to()).withStyle(ChatFormatting.GRAY);
            for (ServerPlayer op : server.getPlayerList().getPlayers()) if (op.hasPermissions(2)) op.sendSystemMessage(line);
            // the move itself was silent: now it is a leaving like any other, here and on the other servers
            server.getPlayerList().broadcastSystemMessage(Component.translatable("multiplayer.player.left", u.name()).withStyle(ChatFormatting.YELLOW), false);
            NetworkSync.leftNowhere(u.name(), e.getKey());
        }
    }

    /** A side world: everyone goes home (before the world is reset). */
    public static void evacuate() {
        if (server == null) return;
        server.execute(() -> {
            NetworkSync.Peer home = NetworkSync.portalTarget();
            evacuateUntil = System.currentTimeMillis() + 30_000;
            if (home == null || !home.bus() || !home.running()) {
                // main cannot take anyone now: nobody is sent off, and the launcher must not reset
                // a world whose players' newest state would be lost with it
                KronwerkeCore.LOGGER.warn("Evacuation asked, but main is not reachable; the reset waits");
                NetworkSync.evacuationFailed("main is not reachable");
                return;
            }
            for (ServerPlayer p : new ArrayList<>(server.getPlayerList().getPlayers())) {
                evacuating.add(p.getUUID());
                p.sendSystemMessage(Text.t("portal.evacuate", "Diese Welt wird zurückgesetzt. Du reist jetzt nach Hause.").withStyle(ChatFormatting.GOLD));
                depart(p, home, null);
            }
        });
    }

    /**
     * A side world of main: players come from main and their state goes back there. Not main,
     * and not a server that stands on its own (the event server keeps its players to itself).
     */
    static boolean side() {
        return !Role.main() && !Role.standalone();
    }

    /** A side world: the player logs out here (not by a move), so main gets the newest state. */
    public static void onLogout(ServerPlayer p) {
        UUID id = p.getUUID();
        inPortal.remove(id);
        if (NetworkSync.refused(id)) return; // turned away at the door: they were never here
        String movedTo = leaving.remove(id);
        if (movedTo != null) {
            movedOut.put(id, new Arrival(movedTo, System.currentTimeMillis() + 5_000));
            return;
        }
        if (!side() || p instanceof de.kronwerke.core.loadtest.LoadBot) return;
        NetworkSync.Peer home = NetworkSync.portalTarget();
        if (home == null) return;
        JsonObject data = new JsonObject();
        data.addProperty("uuid", id.toString());
        data.addProperty("nbt", encode(p.saveWithoutId(new CompoundTag())));
        progress(p, data);
        Crossing.resume(p, data);
        JsonObject extra = de.kronwerke.core.share.Share.pack(p, Compat.collect(p));
        if (extra != null) data.add("extra", extra);
        // delivered until main confirms it wrote it, also across a main restart
        HomeReports.report(id, "player.home", data);
    }

    /** A side world stops: everyone's state goes home now, while the bus is still there. */
    public static void onStopping() {
        if (server == null || !side()) return;
        for (ServerPlayer p : new ArrayList<>(server.getPlayerList().getPlayers())) {
            onLogout(p);
            leaving.put(p.getUUID(), "stop"); // their logout a moment later is not sent again
        }
        HomeReports.stop(); // what main has not confirmed goes out again after the next start
    }

    private static void checkpoints() {
        NetworkSync.Peer home = NetworkSync.portalTarget();
        if (home == null || !home.bus()) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (leaving.containsKey(p.getUUID())) continue;
            JsonObject data = new JsonObject();
            data.addProperty("uuid", p.getUUID().toString());
            data.addProperty("nbt", encode(p.saveWithoutId(new CompoundTag())));
            progress(p, data);
            // the backpack contents of the same moment, so a crash here restores both from
            // one point in time (Compat only reads, nothing leaves this world)
            JsonObject backpacks = Compat.collect(p);
            if (backpacks != null) data.add("backpacks", backpacks);
            HomeReports.report(p.getUUID(), "player.checkpoint", data);
        }
    }

    // ---- arriving ----

    public static void onMessage(String from, String topic, JsonObject d) {
        if (server == null) return;
        server.execute(() -> {
            try {
                switch (topic) {
                    case "player.handoff" -> handoff(from, d);
                    case "player.ready" -> ready(from, d);
                    case "player.home", "player.checkpoint" -> home(from, d, topic.equals("player.home"));
                    case "player.claimed" -> {
                        UUID id = UUID.fromString(str(d, "uuid"));
                        expected.remove(id);
                        if (!Role.main()) HomeReports.claimed(id);
                    }
                    case "player.ack" -> {
                        if (!Role.main()) HomeReports.acked(UUID.fromString(str(d, "uuid")), d.get("rseq").getAsLong());
                    }
                    case "player.pull" -> {
                        if (!Role.main()) HomeReports.pull(UUID.fromString(str(d, "uuid")));
                    }
                    case "player.none" -> {
                        if (Role.main()) pullAnswered(from, UUID.fromString(str(d, "uuid")));
                    }
                    case "player.kick" -> {
                        ServerPlayer other = server.getPlayerList().getPlayer(UUID.fromString(str(d, "uuid")));
                        if (other != null && NetworkSync.peer(from) != null && NetworkSync.peer(from).role().equals("main")) {
                            other.connection.disconnect(Component.translatable("multiplayer.disconnect.duplicate_login"));
                        }
                    }
                    case "player.via" -> {
                        if (Role.main()) AwayData.get(server).moved(UUID.fromString(str(d, "uuid")), str(d, "to"));
                    }
                    case "player.cancel" -> cancelled(from, d);
                    case "kw.items" -> receiveItems(from, d);
                    case "kw.items.ok" -> {
                        ItemSend sent = itemSends.remove(str(d, "sid"));
                        if (sent != null && d.get("lost") instanceof JsonArray lost && !lost.isEmpty()) drop(sent); // unknown there: back here
                    }
                    default -> {
                        // a newer Core's topic
                    }
                }
            } catch (RuntimeException | IOException e) {
                KronwerkeCore.LOGGER.warn("{} from {}: {}", topic, from, e.toString());
            }
        });
    }

    private static void handoff(String from, JsonObject d) throws IOException {
        handoff(from, d, System.currentTimeMillis() + 8_000);
    }

    /**
     * Takes a player in. When the place they arrive at needs chunks that are not loaded yet (a
     * Nether portal far from any other, the End's platform), the chunk system loads them in
     * the background first and the handoff waits, so this server never stops for a world
     * generation; after the deadline it goes on anyway.
     */
    private static void handoff(String from, JsonObject d, long deadline) throws IOException {
        UUID id = UUID.fromString(str(d, "uuid"));
        if (server.getPlayerList().getPlayer(id) != null) return; // here already: the old move is stale
        CompoundTag tag = decode(str(d, "nbt"));
        JsonObject a = d.get("arrive") instanceof JsonObject o ? o : null;
        if (System.currentTimeMillis() < deadline && !Crossing.prepared(server, a, tag)) {
            parked.add(new Parked(from, d, deadline));
            return;
        }
        if (Role.main()) {
            AwayData away = AwayData.get(server);
            AwayData.Back b = Crossing.arrive(server, id, a, tag);
            if (b == null && a != null) b = de.kronwerke.core.share.Share.arrive(a);
            if (b == null) b = away.back(id);
            place(tag, b == null ? spawn(server) : b);
            keepFromHere(id, tag, from);
            // kept until the player is here, so a cancelled move can put the away state back
            if (away.where(id) != null) undo.put(id, new Undo(away.where(id), away.back(id), System.currentTimeMillis() + 90_000));
            away.home(id);
        } else {
            AwayData.Back b = Crossing.arrive(server, id, a, tag);
            if (b == null && a != null) b = de.kronwerke.core.share.Share.arrive(a); // a waystone of this server
            if (b == null) b = Dimensions.dimensionServer() ? Crossing.fallback(server, tag) : Hub.arrival(server);
            place(tag, b);
            CompoundTag own = tag.getCompound("NeoForgeData");
            if (d.get("origin") instanceof JsonObject o && inFarm()) {
                CompoundTag from0 = new CompoundTag();
                from0.putString("server", str(o, "server"));
                from0.putString("dim", str(o, "dim"));
                from0.putDouble("x", o.get("x").getAsDouble());
                from0.putDouble("y", o.get("y").getAsDouble());
                from0.putDouble("z", o.get("z").getAsDouble());
                from0.putFloat("yaw", o.get("yaw").getAsFloat());
                own.put(ORIGIN, from0);
            } else {
                own.remove(ORIGIN); // came in another way: the portal here leads to the main world
            }
            tag.put("NeoForgeData", own);
            // the mining world's overworld is not main's: a bed on main means nothing there
            if (!Dimensions.dimensionServer()) for (String k : SPAWN_TAGS) tag.remove(k);
        }
        writePlayer(id, tag);
        writeProgress(id, d);
        if (d.get("extra") instanceof JsonObject x) {
            Compat.restore(server, x);
            de.kronwerke.core.share.Share.unpack(id, x);
        }
        de.kronwerke.core.goal.StageLink.received(id, d);
        expected.put(id, new Arrival(from, System.currentTimeMillis() + 90_000));
        JsonObject r = withId(d);
        r.addProperty("uuid", id.toString());
        NetworkSync.send(from, "player.ready", r, null);
    }

    /** main: a player left a side world without a move, or a side world's checkpoint. */
    private static void home(String from, JsonObject d, boolean final_) throws IOException {
        if (!Role.main()) return;
        UUID id = UUID.fromString(str(d, "uuid"));
        homeApply(from, id, d, final_);
        if (pulls.containsKey(id)) pulls.put(id, -System.currentTimeMillis()); // a login that waited for this may go on
        // written (or not wanted here): the side world stops sending it. An exception above
        // leaves it unconfirmed, so it comes again.
        if (d.has("rseq")) {
            JsonObject a = new JsonObject();
            a.addProperty("uuid", id.toString());
            a.addProperty("rseq", d.get("rseq").getAsLong());
            NetworkSync.send(from, "player.ack", a, null);
        }
    }

    private static void homeApply(String from, UUID id, JsonObject d, boolean final_) throws IOException {
        if (server.getPlayerList().getPlayer(id) != null) return; // already back here: theirs wins
        AwayData away = AwayData.get(server);
        AwayData.Back b = away.back(id);
        // only the server main sent the player to may speak for them: anything else is an old
        // copy (a direct join, a stale side world) and must never overwrite the player here
        if (!from.equals(away.where(id))) {
            if (final_) KronwerkeCore.LOGGER.warn("{} sent {} home, but they are not away there; ignored", from, id);
            return;
        }
        CompoundTag tag = decode(str(d, "nbt"));
        place(tag, b == null ? spawn(server) : b);
        keepFromHere(id, tag, from);
        writePlayer(id, tag);
        writeProgress(id, d);
        if (d.get("extra") instanceof JsonObject x) {
            Compat.restore(server, x);
            de.kronwerke.core.share.Share.unpack(id, x);
        }
        if (d.get("backpacks") instanceof JsonObject bp) Compat.restore(server, bp);
        if (final_) {
            away.home(id);
            if (d.get("resume") instanceof JsonObject r) away.resume(id, from, Crossing.arrive(server, id, r, tag));
        }
    }

    /**
     * main: parts of the player file that only make sense here and stay as main knows them
     * (network.keepOnMain, by tag name wherever it sits): the waystones a player activated
     * point at main's world, and a side world must not change them.
     */
    private static final List<String> SPAWN_TAGS = List.of("SpawnX", "SpawnY", "SpawnZ", "SpawnAngle", "SpawnDimension", "SpawnForced");

    private static void keepFromHere(UUID id, CompoundTag incoming, String from) {
        Path f = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat");
        // a bed in the mining world is a bed in its overworld, not in main's: main keeps its own
        // respawn point (and none if it had none). The Nether and End servers share main's
        // dimensions, their anchors are real and travel on.
        NetworkSync.Peer peer = NetworkSync.peer(from);
        boolean sameWorld = peer != null && Dimensions.isDimensionRole(peer.role());
        CompoundTag old = null;
        try {
            if (Files.exists(f)) old = NbtIo.readCompressed(f, NbtAccounter.unlimitedHeap());
        } catch (IOException | RuntimeException e) {
            KronwerkeCore.LOGGER.warn("Could not read main's file of {}: {}", id, e.toString());
        }
        if (!sameWorld) {
            for (String k : SPAWN_TAGS) {
                incoming.remove(k);
                if (old != null && old.contains(k)) incoming.put(k, old.get(k).copy());
            }
        }
        if (old == null) return;
        try {
            for (String key : de.kronwerke.core.config.KronwerkeConfig.KEEP_ON_MAIN.get()) {
                List<String> path = new ArrayList<>();
                Tag t = findKey(old, key, path);
                if (t == null) continue;
                List<String> inPath = new ArrayList<>();
                Tag theirs = findKey(incoming, key, inPath);
                // main's own part wins, but lists are joined: the waystones a player found in
                // the mining world stay known there instead of being forgotten at every return
                putAt(incoming, path, theirs == null ? t.copy() : merged(t.copy(), theirs));
            }
        } catch (RuntimeException e) {
            KronwerkeCore.LOGGER.warn("Could not keep main's part of {}: {}", id, e.toString());
        }
    }

    /** Main's tag with every list in it joined with the same list from the other side. */
    private static Tag merged(Tag mine, Tag theirs) {
        if (mine instanceof CompoundTag m && theirs instanceof CompoundTag t) {
            for (String k : m.getAllKeys()) if (t.contains(k)) m.put(k, merged(m.get(k), t.get(k)));
            for (String k : t.getAllKeys()) if (!m.contains(k) && t.get(k) instanceof ListTag) m.put(k, t.get(k).copy());
            return m;
        }
        if (mine instanceof ListTag m && theirs instanceof ListTag t && (m.isEmpty() || t.isEmpty() || m.getElementType() == t.getElementType())) {
            Set<String> seen = new HashSet<>();
            for (Tag e : m) seen.add(e.toString());
            for (Tag e : t) if (seen.add(e.toString())) m.add(e.copy());
            return m;
        }
        return mine;
    }

    private static Tag findKey(CompoundTag c, String key, List<String> path) {
        if (c.contains(key)) {
            path.add(key);
            return c.get(key);
        }
        for (String k : c.getAllKeys()) {
            if (c.get(k) instanceof CompoundTag inner) {
                path.add(k);
                Tag t = findKey(inner, key, path);
                if (t != null) return t;
                path.remove(path.size() - 1);
            }
        }
        return null;
    }

    private static void putAt(CompoundTag c, List<String> path, Tag value) {
        CompoundTag at = c;
        for (int i = 0; i < path.size() - 1; i++) {
            CompoundTag next = at.get(path.get(i)) instanceof CompoundTag n ? n : new CompoundTag();
            at.put(path.get(i), next);
            at = next;
        }
        at.put(path.get(path.size() - 1), value);
    }

    /** Sets where a player file puts its player: dimension, position, facing, no speed. */
    private static void place(CompoundTag tag, AwayData.Back b) {
        tag.putString("Dimension", b.dim());
        ListTag pos = new ListTag();
        pos.add(DoubleTag.valueOf(b.x()));
        pos.add(DoubleTag.valueOf(b.y()));
        pos.add(DoubleTag.valueOf(b.z()));
        tag.put("Pos", pos);
        ListTag motion = new ListTag();
        for (int i = 0; i < 3; i++) motion.add(DoubleTag.valueOf(0));
        tag.put("Motion", motion);
        ListTag rot = new ListTag();
        rot.add(FloatTag.valueOf(b.yaw()));
        rot.add(FloatTag.valueOf(0));
        tag.put("Rotation", rot);
        tag.putFloat("FallDistance", 0);
        tag.remove("RootVehicle");
        tag.remove("enteredNetherPosition");
    }

    static AwayData.Back spawn(MinecraftServer s) {
        ServerLevel o = s.overworld();
        BlockPos sp = o.getSharedSpawnPos();
        int y = o.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sp.getX(), sp.getZ());
        return new AwayData.Back(Level.OVERWORLD.location().toString(), sp.getX() + 0.5, Math.max(y, sp.getY()), sp.getZ() + 0.5, 0);
    }

    private static void writePlayer(UUID id, CompoundTag tag) throws IOException {
        Path dir = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        Files.createDirectories(dir);
        Path tmp = dir.resolve(id + ".kwtmp");
        NbtIo.writeCompressed(tag, tmp);
        Files.move(tmp, dir.resolve(id + ".dat"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    /** Advancements and statistics live in files of their own; they travel too. */
    private static void progress(ServerPlayer p, JsonObject data) {
        try {
            p.getAdvancements().save();
            p.getStats().save();
            Path adv = server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(p.getUUID() + ".json");
            Path stats = server.getWorldPath(LevelResource.PLAYER_STATS_DIR).resolve(p.getUUID() + ".json");
            if (Files.exists(adv)) data.addProperty("advancements", Files.readString(adv));
            if (Files.exists(stats)) data.addProperty("stats", Files.readString(stats));
        } catch (IOException | RuntimeException e) {
            KronwerkeCore.LOGGER.warn("Advancements of {} did not travel: {}", p.getGameProfile().getName(), e.toString());
        }
        // what the player has done for the villagers and unlocked (village/States)
        de.kronwerke.core.village.States.pack(p, data);
    }

    private static void writeProgress(UUID id, JsonObject d) throws IOException {
        de.kronwerke.core.village.States.received(server, id, d);
        for (String[] k : new String[][] {{"advancements", "adv"}, {"stats", "stats"}}) {
            if (!d.has(k[0])) continue;
            Path dir = server.getWorldPath(k[0].equals("stats") ? LevelResource.PLAYER_STATS_DIR : LevelResource.PLAYER_ADVANCEMENTS_DIR);
            Files.createDirectories(dir);
            Path tmp = dir.resolve(id + ".kwtmp");
            Files.writeString(tmp, d.get(k[0]).getAsString());
            Files.move(tmp, dir.resolve(id + ".json"), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
    }

    /** After the gate: a player who came by a move sees the arrival; main forgets who was away. */
    public static void onLogin(ServerPlayer p) {
        UUID id = p.getUUID();
        Arrival a = expected.remove(id);
        undo.remove(id);
        de.kronwerke.core.goal.StageLink.onLogin(p);
        Crossing.onLogin(p, a != null);
        if (a != null) {
            // arriving with main's newer state: an older report from the last visit is void
            if (!Role.main()) HomeReports.claimed(id);
            arrived.put(id, new Arrival(a.from(), System.currentTimeMillis() + 6_000));
            send(p, TravelPayload.ARRIVE, null);
            p.level().playSound(null, p.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.4f);
        } else if (Role.main()) {
            // came straight to main while main thought them away (a side world went down): the
            // file has the last checkpoint; the side world must not take them back with its own
            AwayData away = AwayData.get(server);
            AwayData.Back b = away.back(id);
            String was = away.where(id);
            pulls.remove(id);
            if (b != null) {
                away.home(id);
                if (was != null) {
                    JsonObject d = new JsonObject();
                    d.addProperty("uuid", id.toString());
                    NetworkSync.send(was, "player.claimed", d, null);
                }
            }
        }
    }

    // ---- items through the portal ----

    private static void sendItem(ItemEntity item) {
        NetworkSync.Peer target = Role.main() || inFarm() ? NetworkSync.portalTarget() : farm(); // from the Nether or the End: into the farm world
        if (target == null || !target.bus() || !target.running() || !NetworkSync.on()) return;
        ItemStack stack = item.getItem();
        if (stack.isEmpty()) return;
        JsonObject data = new JsonObject();
        JsonArray list = new JsonArray();
        Tag t = stack.save(item.level().registryAccess());
        if (!(t instanceof CompoundTag c)) return;
        list.add(encode(c));
        data.add("items", list);
        JsonObject extra = Compat.collect(c, "a thrown " + stack.getHoverName().getString());
        if (extra != null) data.add("extra", extra);
        Entity owner = item.getOwner();
        if (owner != null) data.addProperty("thrower", owner.getUUID().toString());
        String id = UUID.randomUUID().toString();
        data.addProperty("sid", id);
        itemSends.put(id, new ItemSend(item.level().dimension(), item.getX(), item.getY(), item.getZ(), List.of(stack.copy()), System.currentTimeMillis() + 10_000));
        item.discard();
        NetworkSync.send(target.name(), "kw.items", data, id);
    }

    /** The launcher's answer to a send: delivered to the target's mod, or not. */
    public static void sent(String id, boolean delivered) {
        if (server == null) return;
        server.execute(() -> {
            if (delivered) {
                // on the other server's socket, not yet in its world: kept until it says so
                // (kw.items.ok), and dropped back here if it never does (review R3-10)
                ItemSend s = itemSends.get(id);
                if (s != null) itemSends.put(id, new ItemSend(s.dim(), s.x(), s.y(), s.z(), s.stacks(), System.currentTimeMillis() + 20_000));
                return;
            }
            ItemSend s = itemSends.remove(id);
            if (s != null) drop(s);
            Departure d = pending.remove(id);
            if (d != null) {
                Crossing.failed(d.player(), d.target(), d.arrive());
                ServerPlayer p = server.getPlayerList().getPlayer(d.player());
                if (p != null) send(p, TravelPayload.CANCEL, null);
            }
        });
    }

    private static void drop(ItemSend s) {
        ServerLevel level = server.getLevel(s.dim());
        if (level == null) return;
        for (ItemStack st : s.stacks()) {
            ItemEntity e = new ItemEntity(level, s.x(), s.y(), s.z(), st);
            e.setPickUpDelay(40);
            level.addFreshEntity(e);
        }
    }

    private static void receiveItems(String from, JsonObject d) throws IOException {
        AwayData.Back at;
        if (Role.main()) {
            UUID thrower = d.has("thrower") ? UUID.fromString(str(d, "thrower")) : null;
            AwayData.Back b = thrower == null ? null : AwayData.get(server).back(thrower);
            at = b == null ? spawn(server) : b;
        } else {
            at = Hub.arrival(server);
        }
        ServerLevel level = server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(at.dim())));
        if (level == null) level = server.overworld();
        level.getChunk(BlockPos.containing(at.x(), at.y(), at.z())); // loaded, so the items are kept
        if (d.get("extra") instanceof JsonObject x) Compat.restore(server, x); // a thrown backpack's contents
        JsonArray lost = new JsonArray();
        for (JsonElement e : d.getAsJsonArray("items")) {
            CompoundTag raw = decode(e.getAsString());
            ItemStack st = ItemStack.parseOptional(level.registryAccess(), raw);
            if (st.isEmpty()) {
                KronwerkeCore.LOGGER.warn("An item thrown through the portal from {} is unknown here and goes back: {}", from, raw.getString("id"));
                lost.add(raw.getString("id"));
                continue;
            }
            ItemEntity ie = new ItemEntity(level, at.x(), at.y() + 0.5, at.z(), st, 0, 0.1, 0);
            ie.setPickUpDelay(10);
            level.addFreshEntity(ie);
        }
        if (d.has("sid")) {
            JsonObject ok = new JsonObject();
            ok.addProperty("sid", str(d, "sid"));
            ok.add("lost", lost);
            NetworkSync.send(from, "kw.items.ok", ok, null);
        }
    }

    // ---- the Tiefgräber: Haste in the mining world ----

    private static void tiefgraeber() {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (Compat.hasPower(p, "tiefgraeber")) {
                p.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 220, 0, true, false, true));
            }
        }
    }

    // ---- small things ----

    private static void send(ServerPlayer p, int phase, NetworkSync.Peer target) {
        String label = target == null ? "" : target.label();
        int color = target == null ? 0x8bb6dc : target.color();
        PacketDistributor.sendToPlayer(p, new TravelPayload(phase, label, color));
    }

    private static JsonObject withId(JsonObject d) {
        JsonObject r = new JsonObject();
        r.addProperty("id", str(d, "id"));
        return r;
    }

    public static String encode(CompoundTag tag) {
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            NbtIo.writeCompressed(tag, out);
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static CompoundTag decode(String s) throws IOException {
        return NbtIo.readCompressed(new ByteArrayInputStream(Base64.getDecoder().decode(s)), NbtAccounter.unlimitedHeap());
    }

    static String str(JsonObject o, String key) {
        JsonElement e = o == null ? null : o.get(key);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }
}
