package de.kronwerke.core.event;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import de.kronwerke.core.Text;
import de.kronwerke.core.config.KronwerkeConfig;
import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.EventData.Pos;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Hunt.Runner;
import de.kronwerke.core.village.VillageNet;
import de.kronwerke.core.village.logic.Texts;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetCameraPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The commentator mode of the hunt (docs/EVENT.md): whoever runs the evening and is in
 * spectator mode (an operator, or a name in exclude of event.json) sees every group of the
 * hunt, where it is and since when (packet hunt_cast, once a second), and follows a player
 * with the camera as /spectate does, also when the player's train takes them into another
 * dimension: the camera then waits until the player has arrived and goes after them. While
 * following, the commentator's game is given the followed player's view without anything only
 * that player may read (their piece of the riddle, the hints, the answers), so the travel car
 * shows its snowstorm and its landscape as it does for the rider. Listening passes the voices
 * of the followed group on to the commentator alone. Leaving spectator mode ends all of it at
 * once; the commentator never plays (event/EventMode.participant), in whatever mode.
 */
public final class EventCast {
    /** What a commentator's game is told of the followed player's view: nothing that is theirs alone to read. */
    private static final String[] SHOWN = {"state", "minute", "finale_at", "ride_s", "scenery", "station", "partners", "there", "contacts", "stations", "open"};

    private static final class Cast {
        /** In the commentator mode now. */
        boolean on;
        /** Whom the camera follows; null for the own, free camera. */
        UUID followed;
        /** Whom it followed last (also after the free camera and a change of the game mode). */
        UUID last;
        /** The entity the camera was put on, to tell a respawn from the commentator stepping out. */
        Entity attached;
        boolean listen;
        /** The tick at which the camera goes onto the followed player again after both changed dimension; -1 none. */
        long attachAt = -1;
        /** Ticks at which the camera is named to the game again: after a jump the player is a new entity there. */
        final List<Long> resend = new ArrayList<>();
        Vec3 lastPos;
        String lastView = "", lastOverview = "";
        /** Taken off the others' tab list when the mode began. */
        boolean hidden;
    }

    private static final Map<UUID, Cast> casts = new HashMap<>();

    private EventCast() {
    }

    static void listen() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            Cast c = casts.remove(e.getEntity().getUUID());
            if (c != null && c.listen) listeners();
        });
        // whoever comes in gets the whole tab list from the game: the anonymous commentators come off it again
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer joined) || casts.isEmpty()) return;
            for (var en : casts.entrySet()) {
                if (!en.getValue().on || !en.getValue().hidden || en.getKey().equals(joined.getUUID())) continue;
                joined.connection.send(listed(joined.server, en.getKey(), false));
            }
        });
    }

    // ---- anonymous: off the others' tab list ----

    /** The game's own entry change "listed" for one player, which its packet only builds for true. */
    private static net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket listed(MinecraftServer s, UUID id, boolean listed) {
        net.minecraft.network.RegistryFriendlyByteBuf buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), s.registryAccess());
        try {
            buf.writeEnumSet(java.util.EnumSet.of(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED),
                    net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.class);
            buf.writeVarInt(1);
            buf.writeUUID(id);
            buf.writeBoolean(listed);
            return net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.STREAM_CODEC.decode(buf);
        } finally {
            buf.release();
        }
    }

    /** The commentator off (or back on) every other player's tab list. */
    private static void show(ServerPlayer p, boolean listed) {
        var packet = listed(p.server, p.getUUID(), listed);
        for (ServerPlayer o : p.server.getPlayerList().getPlayers()) if (o != p) o.connection.send(packet);
    }

    /** Back in the world after the commentator mode: not inside a wall (a car, a station), or at the lobby when so set. */
    private static void outOfTheWay(ServerPlayer p) {
        if (KronwerkeConfig.CASTER_OUT_TO_LOBBY.get()) {
            Pos lobby = EventMode.hunt() == null ? null : EventMode.hunt().rules().lobby();
            if (lobby != null) {
                EventTrains.jump(p, lobby.dim(), new Vec3(lobby.x(), lobby.y(), lobby.z()), p.getYRot(), p.getXRot(), false);
                return;
            }
        }
        ServerLevel level = p.serverLevel();
        net.minecraft.core.BlockPos at = p.blockPosition();
        for (int up = 0; up <= 24; up++) {
            net.minecraft.core.BlockPos feet = at.above(up);
            if (level.getBlockState(feet).getCollisionShape(level, feet).isEmpty()
                    && level.getBlockState(feet.above()).getCollisionShape(level, feet.above()).isEmpty()) {
                if (up > 0) p.teleportTo(level, p.getX(), feet.getY(), p.getZ(), p.getYRot(), p.getXRot());
                return;
            }
        }
    }

    // ---- who ----

    /** Whether the player is a commentator now: on a server with a hunt, in spectator mode, an operator or on the list of those who run the evening. */
    static boolean caster(ServerPlayer p) {
        if (!EventMode.on() || EventMode.stopped() || !KronwerkeConfig.SPEC.isLoaded() || !KronwerkeConfig.CASTER.get()) return false;
        if (p.connection == null || p instanceof net.neoforged.neoforge.common.util.FakePlayer || p instanceof de.kronwerke.core.loadtest.LoadBot) return false;
        if (de.kronwerke.core.camera.Camera.is(p) || !p.isSpectator()) return false;
        return p.hasPermissions(2) || EventMode.excluded(p);
    }

    /** In the commentator mode right now. */
    static boolean casting(ServerPlayer p) {
        Cast c = casts.get(p.getUUID());
        return c != null && c.on;
    }

    /** The commentators whose camera follows this player. */
    static List<ServerPlayer> following(ServerPlayer target) {
        List<ServerPlayer> out = new ArrayList<>();
        if (casts.isEmpty()) return out;
        for (var e : casts.entrySet()) {
            if (!e.getValue().on || !target.getUUID().equals(e.getValue().followed)) continue;
            ServerPlayer p = target.server.getPlayerList().getPlayer(e.getKey());
            if (p != null) out.add(p);
        }
        return out;
    }

    static void clear() {
        casts.clear();
    }

    // ---- every tick ----

    static void tick(MinecraftServer server) {
        long now = server.getTickCount();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            boolean want = caster(p);
            Cast c = casts.get(p.getUUID());
            if (want && (c == null || !c.on)) {
                if (c == null) casts.put(p.getUUID(), c = new Cast());
                enter(p, c);
            } else if (!want && c != null && c.on) {
                leave(p, c);
            }
            if (want) camera(p, c, now);
        }
    }

    /**
     * Into the commentator mode (spectator mode came): always with the own, free camera. It used
     * to go straight back onto whom it followed last, and who only wanted to fly was held fast.
     */
    private static void enter(ServerPlayer p, Cast c) {
        c.on = true;
        c.hidden = KronwerkeConfig.CASTER_HIDDEN.get();
        if (c.hidden) show(p, false);
        c.lastView = "";
        c.lastOverview = "";
        c.followed = null;
        c.attached = null;
        send(p, c);
        overview(p, c);
    }

    /** Out of it (another game mode came, or the hunt stopped): the own camera, nothing on the screen, out of every group's ear. */
    private static void leave(ServerPlayer p, Cast c) {
        c.on = false;
        if (c.hidden) {
            c.hidden = false;
            show(p, true);
        }
        c.followed = null;
        c.attached = null;
        c.attachAt = -1;
        c.resend.clear();
        if (p.getCamera() != p) p.setCamera(p);
        if (c.listen) {
            c.listen = false;
            listeners();
        }
        // a game mode that plays: not stuck in the wall of the car or the room the camera was in
        if (!p.isSpectator() && p.connection != null) outOfTheWay(p);
        if (p.connection != null && p.connection.hasChannel(EventNet.View.TYPE)) {
            JsonObject off = new JsonObject();
            off.addProperty("on", false);
            PacketDistributor.sendToPlayer(p, new EventNet.View(VillageNet.pack(off)));
            PacketDistributor.sendToPlayer(p, new EventNet.Cast(VillageNet.pack(new JsonObject())));
        }
        c.lastView = "";
        c.lastOverview = "";
    }

    /** Somebody the camera can follow: in the world and not watching themselves. */
    private static boolean followable(ServerPlayer t) {
        return t != null && !t.isRemoved() && !t.isSpectator() && !de.kronwerke.core.camera.Camera.is(t);
    }

    /** Where the camera stands each tick: on the followed player, after them into another dimension, or free. */
    private static void camera(ServerPlayer p, Cast c, long now) {
        Entity cam = p.getCamera();
        if (c.followed == null) {
            // a click on a player in spectator mode follows them as the keys do
            if (cam != p && cam instanceof ServerPlayer other && followable(other)) clicked(p, c, other);
            return;
        }
        ServerPlayer t = p.server.getPlayerList().getPlayer(c.followed);
        if (!followable(t)) {
            // gone (left the game, or watching themselves): the camera stays where it was, free
            free(p, c);
            return;
        }
        if (t.level() != p.level()) {
            // the train took them into another dimension: the commentator goes there, the camera follows once they are there
            if (c.attachAt < 0 || now > c.attachAt + 100) {
                p.teleportTo(t.serverLevel(), t.getX(), t.getY(), t.getZ(), t.getYRot(), t.getXRot());
                c.attachAt = now + 10;
                c.attached = null;
            }
            return;
        }
        if (c.attachAt >= 0) {
            if (now < c.attachAt) return;
            c.attachAt = -1;
            attach(p, c, t, now);
        } else if (cam != t) {
            if (cam == p && c.attached == t) {
                // the commentator stepped out (the sneak key of spectator mode)
                free(p, c);
                return;
            }
            if (cam != p && cam instanceof ServerPlayer other && followable(other)) {
                // clicked on somebody else
                clicked(p, c, other);
                return;
            } else {
                // the player is a new entity (came back) or the camera was taken off by the game: onto them again
                attach(p, c, t, now);
            }
        } else if (c.lastPos != null && c.lastPos.distanceToSqr(t.position()) > 24 * 24) {
            // a jump in the same dimension (from car to car): the game drops the player and makes them anew, the camera is named again
            schedule(c, now);
        }
        c.lastPos = t.position();
        for (var it = c.resend.iterator(); it.hasNext(); ) {
            if (it.next() > now) continue;
            it.remove();
            if (p.getCamera() == t) p.connection.send(new ClientboundSetCameraPacket(t));
        }
    }

    private static void schedule(Cast c, long now) {
        c.resend.clear();
        c.resend.add(now + 3);
        c.resend.add(now + 12);
        c.resend.add(now + 30);
    }

    /** The camera onto the player (both in one dimension), named to the game a few more times while it makes the player there. */
    private static void attach(ServerPlayer p, Cast c, ServerPlayer t, long now) {
        if (p.getCamera() == t) p.connection.send(new ClientboundSetCameraPacket(t));
        else p.setCamera(t);
        c.attached = t;
        c.lastPos = t.position();
        schedule(c, now);
    }

    /** The game put the camera on a player by a click of spectator mode: followed as by the keys, the camera stays as the game set it. */
    private static void clicked(ServerPlayer p, Cast c, ServerPlayer t) {
        boolean fromFree = c.followed == null;
        if (fromFree) howToLeave(p, t);
        c.followed = t.getUUID();
        c.last = c.followed;
        c.attached = t;
        c.attachAt = -1;
        c.lastPos = t.position();
        c.resend.clear();
        if (fromFree && KronwerkeConfig.CASTER_LISTEN.get()) c.listen = true;
        listeners();
        send(p, c);
        overview(p, c);
    }

    /** Said once when the camera goes onto somebody: how it comes off again. */
    private static void howToLeave(ServerPlayer p, ServerPlayer t) {
        p.displayClientMessage(Text.t("event.cast.leave", "Die Kamera folgt %s. Eine Lauftaste oder Schleichen macht dich wieder frei.", t.getGameProfile().getName()), true);
    }

    /** Follows this player from now on. */
    private static void follow(ServerPlayer p, Cast c, ServerPlayer t) {
        boolean fromFree = c.followed == null;
        if (fromFree) howToLeave(p, t);
        c.followed = t.getUUID();
        c.last = c.followed;
        c.attached = null;
        c.resend.clear();
        long now = p.server.getTickCount();
        if (t.level() != p.level()) {
            p.teleportTo(t.serverLevel(), t.getX(), t.getY(), t.getZ(), t.getYRot(), t.getXRot());
            c.attachAt = now + 10;
        } else {
            c.attachAt = -1;
            if (p.getCamera() != p) p.setCamera(p);
            attach(p, c, t, now);
        }
        // listening of its own accord begins with following; a listening switched off stays off from one player to the next
        if (fromFree && KronwerkeConfig.CASTER_LISTEN.get()) c.listen = true;
        listeners();
        send(p, c);
        overview(p, c);
    }

    /** The own camera again, where the followed player was: a few steps behind their head, looking the way they look. */
    private static void free(ServerPlayer p, Cast c) {
        Entity was = p.getCamera();
        c.followed = null;
        c.attached = null;
        c.attachAt = -1;
        c.resend.clear();
        if (was != p) {
            p.setCamera(p);
            if (was.level() == p.level()) {
                Vec3 back = was.getEyePosition().subtract(was.getLookAngle().scale(3)).subtract(0, p.getEyeHeight(), 0);
                p.teleportTo(p.serverLevel(), back.x, back.y, back.z, was.getYRot(), was.getXRot());
            }
        }
        listeners();
        send(p, c);
        overview(p, c);
    }

    // ---- once a second ----

    static void second(MinecraftServer server) {
        if (casts.isEmpty()) return;
        boolean listening = false;
        for (var e : casts.entrySet()) {
            Cast c = e.getValue();
            if (!c.on) continue;
            listening |= c.listen;
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null) continue;
            send(p, c);
            overview(p, c);
        }
        if (listening) listeners();
    }

    /** The view the commentator's game draws: the followed player's train, their state and partner, nothing of their own to read. */
    private static void send(ServerPlayer p, Cast c) {
        if (p.connection == null || !p.connection.hasChannel(EventNet.View.TYPE)) return;
        String lang = EventMode.lang(p);
        JsonObject o = new JsonObject();
        o.addProperty("on", true);
        o.addProperty("cast", true);
        o.addProperty("title", EventMode.title(lang));
        o.addProperty("phase", EventMode.phaseName());
        o.addProperty("listen", c.listen);
        ServerPlayer t = c.followed == null ? null : p.server.getPlayerList().getPlayer(c.followed);
        if (t != null) {
            o.addProperty("follow", t.getGameProfile().getName());
            o.addProperty("follow_id", t.getUUID().toString());
            // before the camera is on them in their dimension, the commentator's game is not in their train yet
            if (c.attachAt < 0) {
                JsonObject v = EventMode.view(t, lang);
                if (v.has("on") && v.get("on").getAsBoolean()) for (String k : SHOWN) if (v.has(k)) o.add(k, v.get(k));
            }
        }
        String s = o.toString();
        if (s.equals(c.lastView)) return;
        c.lastView = s;
        PacketDistributor.sendToPlayer(p, new EventNet.View(VillageNet.pack(o)));
    }

    private static void overview(ServerPlayer p, Cast c) {
        if (p.connection == null || !p.connection.hasChannel(EventNet.Cast.TYPE)) return;
        JsonObject o = overview(EventMode.lang(p));
        if (c.followed != null) o.addProperty("follow", c.followed.toString());
        o.addProperty("listen", c.listen);
        String s = o.toString();
        if (s.equals(c.lastOverview)) return;
        c.lastOverview = s;
        PacketDistributor.sendToPlayer(p, new EventNet.Cast(VillageNet.pack(o)));
    }

    // ---- the groups ----

    /** A group as the commentator sees it: who, what they do (kind), where, since when (seconds, -1 without). */
    private record Group(List<Runner> members, String kind, Hunt.Place place, long since) {
    }

    /**
     * Every group of the hunt, in a fixed order: the pairs and trios of a station (also on their
     * way there), the trains of those still without a partner, everybody alone; each sorted by
     * the first name in it, the names in a group sorted too. Only who is online.
     */
    private static List<Group> groups() {
        Hunt h = EventMode.hunt();
        long clock = EventMode.clock();
        Map<String, List<Runner>> byKey = new LinkedHashMap<>();
        for (Runner r : h.runners()) {
            if (!r.online()) continue;
            String key;
            if (r.meeting() != null) key = "m" + r.meeting().number;
            else if (r.ride() != null) key = "z" + r.ride().number;
            else key = "p" + r.id;
            byKey.computeIfAbsent(key, k -> new ArrayList<>()).add(r);
        }
        List<Group> out = new ArrayList<>();
        for (List<Runner> ms : byKey.values()) {
            ms.sort(Comparator.comparing(r -> r.name.toLowerCase(Locale.ROOT)));
            Runner first = ms.get(0);
            Hunt.Meeting m = first.meeting();
            Hunt.Ride ride = first.ride();
            String kind;
            Hunt.Place place = null;
            long since = -1;
            if (m != null) {
                place = m.place();
                boolean arrived = false, boarding = false;
                for (Runner r : ms) {
                    arrived |= m.arrived(r.id);
                    boarding |= r.ride() != null && r.ride().boarding();
                }
                if (m.together()) {
                    kind = "station";
                    since = Math.max(0, (clock - m.togetherSince()) / 1000);
                } else if (arrived) {
                    kind = "wait";
                } else if (boarding) {
                    kind = "board";
                } else {
                    kind = "ride";
                }
            } else if (ride != null) {
                if (ride.boarding()) {
                    kind = ride.from == null ? "board" : "solved";
                    place = ride.from;
                } else {
                    kind = "looking";
                    since = Math.max(0, (clock - first.rideSince()) / 1000);
                }
            } else if (first.delivered()) {
                kind = "delivered";
            } else if (first.finale()) {
                kind = "finale";
            } else if (first.inLobby() || h.phase() == Hunt.Phase.ARRIVE) {
                kind = "lobby";
            } else {
                kind = first.at() != null ? "solved" : "free";
                place = first.at();
            }
            out.add(new Group(ms, kind, place, since));
        }
        out.sort(Comparator.comparing(g -> g.members().get(0).name.toLowerCase(Locale.ROOT)));
        return out;
    }

    private static JsonObject overview(String lang) {
        Hunt h = EventMode.hunt();
        long clock = EventMode.clock();
        JsonObject o = new JsonObject();
        o.addProperty("title", EventMode.title(lang));
        o.addProperty("phase", EventMode.phaseName());
        o.addProperty("minute", clock / 60_000);
        int finaleAt = h.rules().finaleAt();
        if (h.phase() == Hunt.Phase.SPREAD && finaleAt > 0) o.addProperty("finale_in", Math.max(0, finaleAt - clock / 60_000));
        if (h.phase() == Hunt.Phase.FINALE) {
            int all = 0, there = 0;
            for (Runner r : h.runners()) {
                // a piece at the treasure stays there when its player leaves
                if (!r.online() && !r.delivered()) continue;
                all++;
                if (r.delivered()) there++;
            }
            o.addProperty("pieces", there);
            o.addProperty("players", all);
        }
        JsonArray groups = new JsonArray();
        for (Group g : groups()) {
            JsonObject x = new JsonObject();
            x.addProperty("kind", g.kind());
            if (g.place() != null) x.addProperty("station", Texts.pick(g.place().def.name(), lang));
            if (g.since() >= 0) x.addProperty("since", g.since());
            JsonArray ms = new JsonArray();
            for (Runner r : g.members()) {
                JsonObject m = new JsonObject();
                m.addProperty("id", r.id);
                m.addProperty("name", r.name);
                m.addProperty("contacts", r.contacts());
                m.addProperty("stations", r.solved() + r.helped());
                ms.add(m);
            }
            x.add("members", ms);
            groups.add(x);
        }
        o.add("groups", groups);
        return o;
    }

    /** Everybody who can be followed, group after group, as the overview lists them. */
    private static List<ServerPlayer> order(MinecraftServer server) {
        List<ServerPlayer> out = new ArrayList<>();
        for (Group g : groups()) {
            for (Runner r : g.members()) {
                ServerPlayer t = server.getPlayerList().getPlayer(UUID.fromString(r.id));
                if (followable(t)) out.add(t);
            }
        }
        return out;
    }

    // ---- listening ----

    /** Who hears whom: every commentator who listens hears the voice chat group of whom they follow. */
    private static void listeners() {
        Map<UUID, List<UUID>> map = new HashMap<>();
        for (var e : casts.entrySet()) {
            Cast c = e.getValue();
            if (!c.on || !c.listen || c.followed == null) continue;
            String key = EventVoice.groupOf(c.followed);
            if (key == null) continue;
            for (UUID member : EventVoice.members(key)) map.computeIfAbsent(member, k -> new ArrayList<>()).add(e.getKey());
        }
        EventVoice.listeners(map);
    }

    private static Component voiceState() {
        if (!EventVoice.there()) return Text.t("event.cast.voice.none", "Der Sprachchat ist auf diesem Server nicht da.");
        if (!EventMode.hunt().rules().voice()) return Text.t("event.cast.voice.off", "Die Sprachgruppen der Jagd sind aus (\"voice\": false in event.json).");
        return null;
    }

    // ---- keys and commands ----

    /** A key of the commentator mode, from the commentator's game: done without a line in the chat. */
    static void key(ServerPlayer p, int what) {
        Cast c = casts.get(p.getUUID());
        if (c == null || !c.on) return;
        switch (what) {
            case EventNet.CastKey.NEXT -> step(p, c, 1);
            case EventNet.CastKey.PREV -> step(p, c, -1);
            case EventNet.CastKey.FREE -> {
                if (c.followed != null || p.getCamera() != p) free(p, c);
            }
            case EventNet.CastKey.LISTEN -> {
                setListen(p, c, !c.listen);
                Component why = voiceState();
                p.displayClientMessage(why != null ? why.copy().withStyle(ChatFormatting.GRAY)
                        : Text.t(c.listen ? "event.cast.listen.on" : "event.cast.listen.off", c.listen ? "Du hörst mit." : "Du hörst nicht mehr mit.").withStyle(ChatFormatting.AQUA), true);
            }
            default -> {
            }
        }
    }

    /** The next (or previous) player in the order of the overview, from whom the camera follows or followed last; the first (or last) without either. */
    private static ServerPlayer step(ServerPlayer p, Cast c, int dir) {
        List<ServerPlayer> all = order(p.server);
        if (all.isEmpty()) return null;
        UUID from = c.followed != null ? c.followed : c.last;
        int at = -1;
        for (int i = 0; i < all.size(); i++) if (all.get(i).getUUID().equals(from)) at = i;
        int next = at < 0 ? (dir > 0 ? 0 : all.size() - 1) : Math.floorMod(at + dir, all.size());
        ServerPlayer t = all.get(next);
        if (!t.getUUID().equals(c.followed)) follow(p, c, t);
        return t;
    }

    private static void setListen(ServerPlayer p, Cast c, boolean on) {
        c.listen = on;
        listeners();
        send(p, c);
        overview(p, c);
    }

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("cast").requires(s -> s.hasPermission(2) || s.getEntity() instanceof ServerPlayer p && EventMode.excluded(p))
                .executes(EventCast::status)
                .then(Commands.literal("next").executes(c -> stepCommand(c, 1)))
                .then(Commands.literal("prev").executes(c -> stepCommand(c, -1)))
                .then(Commands.literal("follow").then(Commands.argument("name", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(names(c.getSource().getServer()), b))
                        .executes(EventCast::followCommand)))
                .then(Commands.literal("free").executes(c -> withCast(c, (p, cast) -> {
                    free(p, cast);
                    return Text.t("event.cast.free", "Freie Kamera");
                })))
                .then(Commands.literal("lobby").executes(c -> withCast(c, (p, cast) -> {
                    Pos l = EventMode.hunt().rules().lobby();
                    if (l == null) return null;
                    free(p, cast);
                    ServerLevel level = EventTrains.level(p.server, l.dim());
                    if (level == null) return null;
                    p.teleportTo(level, l.x(), l.y(), l.z(), p.getYRot(), 10);
                    return Text.t("event.cast.lobby", "In der Lobby");
                })))
                .then(Commands.literal("station").then(Commands.argument("id", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(stations(), b))
                        .executes(EventCast::stationCommand)))
                .then(Commands.literal("listen")
                        .executes(c -> withCast(c, (p, cast) -> listenCommand(p, cast, !cast.listen)))
                        .then(Commands.literal("on").executes(c -> withCast(c, (p, cast) -> listenCommand(p, cast, true))))
                        .then(Commands.literal("off").executes(c -> withCast(c, (p, cast) -> listenCommand(p, cast, false)))));
    }

    private interface Step {
        /** Does it; returns the line for the commentator, or null when it could not. */
        Component run(ServerPlayer p, Cast c);
    }

    private static int withCast(CommandContext<CommandSourceStack> ctx, Step step) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        Cast c = casts.get(p.getUUID());
        if (!EventMode.on()) {
            ctx.getSource().sendFailure(Text.t("event.none", "Gerade läuft keine Jagd."));
            return 0;
        }
        if (c == null || !c.on) {
            ctx.getSource().sendFailure(Text.t("event.cast.spectator", "Der Kommentator-Modus gilt nur im Zuschauermodus (/gamemode spectator)."));
            return 0;
        }
        Component line = step.run(p, c);
        if (line == null) {
            ctx.getSource().sendFailure(Text.t("event.cast.nothing", "Das geht gerade nicht."));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> line.copy().withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static int stepCommand(CommandContext<CommandSourceStack> ctx, int dir) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return withCast(ctx, (p, c) -> {
            ServerPlayer t = step(p, c, dir);
            return t == null ? null : followed(t);
        });
    }

    private static int followCommand(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        String name = StringArgumentType.getString(ctx, "name");
        return withCast(ctx, (p, c) -> {
            ServerPlayer t = p.server.getPlayerList().getPlayerByName(name);
            if (t == null || t == p || !followable(t)) return null;
            follow(p, c, t);
            return followed(t);
        });
    }

    private static Component followed(ServerPlayer t) {
        return Text.t("event.cast.follows", "Folgt: %s", Component.literal(t.getGameProfile().getName()).withStyle(ChatFormatting.GOLD));
    }

    private static Component listenCommand(ServerPlayer p, Cast c, boolean on) {
        setListen(p, c, on);
        Component why = voiceState();
        if (why != null) return why;
        if (!on) return Text.t("event.cast.listen.off", "Du hörst nicht mehr mit.");
        return c.followed == null ? Text.t("event.cast.listen.later", "Du hörst mit, sobald du jemandem folgst.") : Text.t("event.cast.listen.on", "Du hörst mit.");
    }

    /** Over the station's box, looking down at its middle from its south side. */
    private static int stationCommand(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        String id = StringArgumentType.getString(ctx, "id");
        return withCast(ctx, (p, c) -> {
            EventData.Station s = EventMode.hunt().data().station(id);
            if (s == null) return null;
            Pos o = s.origin(), at = s.pos();
            boolean corner = o != null && (o.x() != at.x() || o.z() != at.z());
            double cx = corner ? o.x() + s.box() : at.x(), cy = corner ? o.y() : at.y(), cz = corner ? o.z() + s.box() : at.z();
            ServerLevel level = EventTrains.level(p.server, at.dim());
            if (level == null) return null;
            double ex = cx, ey = cy + s.box() * 0.8 + 8, ez = cz + s.box() * 1.3 + 6;
            double dx = cx - ex, dy = cy - ey, dz = cz - ez;
            float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)), pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
            free(p, c);
            p.teleportTo(level, ex, ey, ez, yaw, pitch);
            return Text.t("event.cast.station", "Über %s", Component.literal(Texts.pick(s.name(), EventMode.lang(p))).withStyle(ChatFormatting.GOLD));
        });
    }

    private static List<String> names(MinecraftServer server) {
        List<String> out = new ArrayList<>();
        if (!EventMode.on()) return out;
        for (Runner r : EventMode.hunt().runners()) if (r.online()) out.add(r.name);
        return out;
    }

    private static List<String> stations() {
        List<String> out = new ArrayList<>();
        if (EventMode.on()) for (EventData.Station s : EventMode.hunt().data().stations()) out.add(s.id());
        return out;
    }

    private static int status(CommandContext<CommandSourceStack> ctx) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return withCast(ctx, (p, c) -> {
            ServerPlayer t = c.followed == null ? null : p.server.getPlayerList().getPlayer(c.followed);
            Component who = t == null ? Text.t("event.cast.free", "Freie Kamera") : followed(t);
            return who.copy().append(Component.literal("  ")).append(Text.t(c.listen ? "event.cast.status.listen" : "event.cast.status.quiet", c.listen ? "(hört mit)" : "(hört nicht mit)"))
                    .append(Component.literal("\n")).append(Text.t("event.cast.help", "/kw cast next | prev | follow <Name> | free | lobby | station <id> | listen on|off").withStyle(ChatFormatting.GRAY));
        });
    }
}
