package de.kronwerke.core.link;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.Text;
import de.kronwerke.core.config.KronwerkeConfig;
import de.kronwerke.core.mixin.PlayerInfoUpdateAccessor;
import de.kronwerke.core.slot.SlotData;
import de.kronwerke.core.slot.SlotManager;
import de.kronwerke.core.tab.TabList;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Kronwerke's servers as one: chat, joins and leaves, and the tab list across every server
 * of the launcher's network, over the launcher's bus. What is shared is set in the launcher
 * (its Network page); this side follows the policy the launcher sends.
 * <p>
 * main also tells the side worlds who is a streamer and what the running goal is, so their
 * tab list looks the same.
 */
public final class NetworkSync {
    /** Another server of the network: how to name it. */
    public record Peer(String name, String label, int color, String role, String host, int port, boolean bus, boolean running) {}

    /** A player on another server, as shown in this server's tab list. */
    record Remote(UUID uuid, String name, String rank, int ping, String skin, String skinSig, String server, String dim) {}

    /** A player on another server for the tab list: the rank, the role of the server, the dimension there. */
    public record RemoteTab(UUID uuid, String rank, String role, String dim) {}

    /** Server thread: everyone on the other servers, as the tab list needs them. */
    public static List<RemoteTab> remoteTab() {
        List<RemoteTab> out = new ArrayList<>();
        for (var e : remote.entrySet()) {
            Peer peer = peers.get(e.getKey());
            for (Remote r : e.getValue()) out.add(new RemoteTab(r.uuid(), r.rank(), peer == null ? "" : peer.role(), r.dim()));
        }
        return out;
    }

    /** A player on another server of the network, with that server's label. */
    public record RemotePlayer(UUID uuid, String name, String server) {}

    /** Server thread: everyone on the other servers. */
    public static List<RemotePlayer> remotePlayers() {
        List<RemotePlayer> out = new ArrayList<>();
        for (var e : remote.entrySet()) {
            Peer peer = peers.get(e.getKey());
            String label = peer == null || peer.label().isEmpty() ? e.getKey() : peer.label();
            for (Remote r : e.getValue()) out.add(new RemotePlayer(r.uuid(), r.name(), label));
        }
        return out;
    }

    private static MinecraftServer server;
    private static Bus bus;
    private static JsonObject policy = new JsonObject();
    private static final Map<String, Peer> peers = new LinkedHashMap<>();
    /** Server thread only: players on the other servers, by server. */
    private static final Map<String, List<Remote>> remote = new HashMap<>();
    private static final Set<UUID> shown = new HashSet<>();
    /** Sent away at the door: their logout is no leave. */
    private static final Set<UUID> refused = new HashSet<>();
    private static volatile Set<String> streamers = Set.of();
    private static volatile String goalLine = "";
    private static int ticks;

    private NetworkSync() {
    }

    // ---- life ----

    public static void start(MinecraftServer s) {
        Moderation.start(s);
        server = s;
        bus = Bus.fromLauncher(m -> s.execute(() -> handle(m)), () -> s.execute(NetworkSync::resync));
        if (bus != null) bus.start();
    }

    public static void stop() {
        if (bus != null) bus.stop();
        bus = null;
        remote.clear();
        shown.clear();
        peers.clear();
    }

    public static boolean on() {
        return bus != null && bus.connected();
    }

    // ---- what other parts ask ----

    /** For the tab list on a side world: a streamer according to main. */
    public static boolean streamer(String name) {
        return streamers.contains(name.toLowerCase());
    }

    /** For the tab list on a side world: the running goal according to main, or empty. */
    public static String goalLine() {
        return goalLine;
    }

    /** Players on the other servers of the network that this one shows. */
    public static int remoteCount() {
        int n = 0;
        for (List<Remote> l : remote.values()) n += l.size();
        return n;
    }

    /** sync.players: player data, and with it the shared network (de.kronwerke.core.share). */
    public static boolean shares() {
        return flag("players");
    }

    private static String chatMode() {
        return policy.has("chat") ? policy.get("chat").getAsString() : "network";
    }

    private static boolean flag(String key) {
        return policy.has(key) && policy.get(key).getAsBoolean();
    }

    // ---- from the bus ----

    private static void handle(JsonObject m) {
        String op = str(m, "op");
        switch (op) {
            case "welcome", "policy" -> {
                if (m.get("policy") instanceof JsonObject p) policy = p;
                peers.clear();
                if (m.get("peers") instanceof JsonArray a) {
                    for (JsonElement e : a) {
                        JsonObject o = e.getAsJsonObject();
                        peers.put(str(o, "name"), new Peer(str(o, "name"), str(o, "label"), color(str(o, "color")), str(o, "role"),
                                str(o, "host"), num(o, "port", 25565), o.has("bus") && o.get("bus").getAsBoolean(),
                                o.has("running") && o.get("running").getAsBoolean()));
                    }
                }
                ownLabel = str(m, "label");
                ownColor = color(str(m, "color"));
                String r = str(m, "reset");
                try {
                    resetAt = r.isEmpty() ? 0 : java.time.Instant.parse(r).toEpochMilli();
                } catch (RuntimeException e) {
                    resetAt = 0;
                }
                for (String gone : new ArrayList<>(remote.keySet())) {
                    if (!peers.containsKey(gone) || !flag("tablist")) setRemote(gone, List.of());
                }
                if (flag("tablist") && m.get("players") instanceof JsonObject all) {
                    for (String from : all.keySet()) setRemote(from, remotes(from, all.getAsJsonArray(from)));
                }
                if (Role.main()) sendState();
            }
            case "chat" -> {
                if (!chatMode().equals("network")) return;
                String rank = m.get("extra") instanceof JsonObject x ? str(x, "rank") : "member";
                MutableComponent line = mark(str(m, "from")).append(TabList.badge(rank))
                        .append(Component.literal("<" + str(m, "player") + "> ").withStyle(ChatFormatting.WHITE))
                        .append(Component.literal(str(m, "text")).withStyle(ChatFormatting.WHITE));
                // a system line: the client's own block list does not see it, /kw ignore does
                String sender = str(m, "uuid");
                server.sendSystemMessage(line);
                for (ServerPlayer o : server.getPlayerList().getPlayers()) if (!ignores(o, sender)) o.sendSystemMessage(line);
            }
            case "join", "leave" -> {
                if (!flag("joins")) return;
                String to = str(m, "to");
                if (op.equals("join") && !str(m, "via").isEmpty()) return; // a move: the leave already said it
                if (op.equals("leave") && to.equals(Role.server())) return; // coming here: the join says it
                if (op.equals("leave") && !to.isEmpty()) return; // a move to another server: nobody left
                // the network is one world to its players: the line reads as on the server it happened on
                server.getPlayerList().broadcastSystemMessage(Component.translatable(op.equals("join") ? "multiplayer.player.joined" : "multiplayer.player.left",
                        str(m, "player")).withStyle(ChatFormatting.YELLOW), false);
            }
            case "players" -> {
                if (flag("tablist")) setRemote(str(m, "from"), remotes(str(m, "from"), withFake(str(m, "from"), m.getAsJsonArray("list"))));
            }
            case "say" -> server.getPlayerList().broadcastSystemMessage(Component.literal("[" + str(m, "who") + "] ").withStyle(ChatFormatting.GOLD)
                    .append(Component.literal(str(m, "text")).withStyle(ChatFormatting.WHITE)), false);
            case "evacuate" -> de.kronwerke.core.portal.Travel.evacuate();
            case "sent" -> de.kronwerke.core.portal.Travel.sent(str(m, "id"), m.has("delivered") && m.get("delivered").getAsBoolean());
            case "message" -> {
                String topic = str(m, "topic");
                if ((topic.startsWith("player.") || topic.startsWith("kw.items")) && m.get("data") instanceof JsonObject d) {
                    if (!d.has("id") && !str(m, "id").isEmpty()) d.addProperty("id", str(m, "id"));
                    de.kronwerke.core.portal.Travel.onMessage(str(m, "from"), topic, d);
                    return;
                }
                if (topic.equals(de.kronwerke.core.tab.Tags.TOPIC) && m.get("data") instanceof JsonObject d) {
                    de.kronwerke.core.tab.Tags.onMessage(d);
                    return;
                }
                if (topic.equals(de.kronwerke.core.goal.StageLink.TOPIC) && m.get("data") instanceof JsonObject d) {
                    de.kronwerke.core.goal.StageLink.onBypassMessage(server, d);
                    return;
                }
                if (topic.equals(de.kronwerke.core.net.HubLink.TOPIC) && m.get("data") instanceof JsonObject d) {
                    de.kronwerke.core.net.HubLink.onMessage(server, str(m, "from"), d);
                    return;
                }
                if (topic.equals(Moderation.TOPIC) && m.get("data") instanceof JsonObject d) {
                    Moderation.onMessage(str(m, "from"), d);
                    return;
                }
                if (topic.equals(de.kronwerke.core.share.Share.TOPIC) && m.get("data") instanceof JsonObject d) {
                    de.kronwerke.core.share.Share.onMessage(str(m, "from"), d);
                    return;
                }
                if (topic.equals(de.kronwerke.core.village.Village.TOPIC) && m.get("data") instanceof JsonObject d) {
                    de.kronwerke.core.village.Village.onMessage(server, d);
                    return;
                }
                if (topic.equals("kw.state") && m.get("data") instanceof JsonObject d) {
                    Set<String> s = new HashSet<>();
                    if (d.get("streamers") instanceof JsonArray a) for (JsonElement e : a) s.add(e.getAsString().toLowerCase());
                    streamers = s;
                    goalLine = str(d, "goal");
                    if (d.has("stage")) de.kronwerke.core.mobs.MobStages.setRemoteStage(d.get("stage").getAsInt());
                    if (d.has("season")) de.kronwerke.core.village.States.remoteSeason(d.get("season").getAsInt());
                    de.kronwerke.core.goal.StageLink.onState(server, d);
                    // main's list of hand-set tags: side worlds catch up after their own restart
                    if (d.get("tags") instanceof JsonObject tags) de.kronwerke.core.tab.Tags.onMessage(tags);
                }
            }
            default -> {
                // pong, sent, error: nothing to do
            }
        }
    }

    /** After every (re)connect: who is here. */
    private static void resync() {
        sendPlayers(null);
        if (Role.main()) sendState();
        de.kronwerke.core.share.Share.resync();
    }

    // ---- to the bus ----

    public static void onChat(ServerChatEvent e) {
        if (!on()) return;
        ServerPlayer p = e.getPlayer();
        String mode = chatMode();
        JsonObject m = op("chat");
        m.addProperty("player", p.getGameProfile().getName());
        m.addProperty("uuid", p.getUUID().toString());
        m.addProperty("text", e.getRawText());
        m.addProperty("scope", mode);
        JsonObject extra = new JsonObject();
        extra.addProperty("rank", TabList.rankOf(p));
        m.add("extra", extra);
        if (mode.equals("radius")) {
            // only who stands close hears it; the console still gets the line
            e.setCanceled(true);
            int r = policy.has("radius") ? policy.get("radius").getAsInt() : 100;
            Component line = Component.translatable("chat.type.text", p.getDisplayName(), e.getMessage());
            for (ServerPlayer o : server.getPlayerList().getPlayers()) {
                if (o.level() == p.level() && o.distanceToSqr(p) <= (double) r * r && !ignores(o, p.getUUID().toString())) o.sendSystemMessage(line);
            }
            server.sendSystemMessage(line);
        }
        bus.send(m);
    }

    /**
     * /kw ignore: whose chat a player does not want to see. Kept in the player's own data, so it
     * travels with them to every server.
     */
    public static boolean ignores(ServerPlayer p, String uuid) {
        if (uuid == null || uuid.isEmpty()) return false;
        var list = p.getPersistentData().getList("kronwerke_ignore", net.minecraft.nbt.Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) if (list.getString(i).startsWith(uuid)) return true;
        return false;
    }

    /** The uuid of a player on another server of the network, by name, or null. */
    public static UUID remoteId(String name) {
        for (List<Remote> l : remote.values()) for (Remote r : l) if (r.name().equalsIgnoreCase(name)) return r.uuid();
        return null;
    }

    /** Adds or removes someone from the player's ignore list; true when they are ignored now. */
    public static boolean toggleIgnore(ServerPlayer p, java.util.UUID other, String name) {
        var tag = p.getPersistentData();
        var list = tag.getList("kronwerke_ignore", net.minecraft.nbt.Tag.TAG_STRING);
        for (int i = 0; i < list.size(); i++) {
            if (list.getString(i).startsWith(other.toString())) {
                list.remove(i);
                tag.put("kronwerke_ignore", list);
                return false;
            }
        }
        list.add(net.minecraft.nbt.StringTag.valueOf(other + " " + name));
        tag.put("kronwerke_ignore", list);
        return true;
    }

    /** A player came: show them the other servers' players, then tell the others. */
    public static void onJoin(ServerPlayer p) {
        for (List<Remote> l : remote.values()) l.removeIf(r -> r.uuid().equals(p.getUUID()));
        shown.remove(p.getUUID());
        List<Remote> all = new ArrayList<>();
        for (List<Remote> l : remote.values()) all.addAll(l);
        if (!all.isEmpty()) p.connection.send(addPacket(all));
        if (!on()) return;
        JsonObject m = op("join");
        m.addProperty("player", p.getGameProfile().getName());
        m.addProperty("uuid", p.getUUID().toString());
        String via = de.kronwerke.core.portal.Travel.arrivedFrom(p.getUUID());
        if (via != null) m.addProperty("via", via);
        bus.send(m);
        sendPlayers(null);
    }

    /** A move that ended nowhere: the other servers hear that the player left. */
    public static void leftNowhere(String name, UUID id) {
        if (!on()) return;
        JsonObject m = op("leave");
        m.addProperty("player", name);
        m.addProperty("uuid", id.toString());
        bus.send(m);
    }

    public static void onLeave(ServerPlayer p) {
        if (refused.remove(p.getUUID()) || !on()) return;
        JsonObject m = op("leave");
        m.addProperty("player", p.getGameProfile().getName());
        m.addProperty("uuid", p.getUUID().toString());
        String to = de.kronwerke.core.portal.Travel.leavingTo(p.getUUID());
        if (to != null && peers.containsKey(to)) m.addProperty("to", to);
        bus.send(m);
        sendPlayers(p.getUUID());
    }

    /** Pings change: the list goes out again every 30 seconds; main also sends its state. */
    public static void onTick(ServerTickEvent.Post e) {
        if (server == null || ++ticks < 600) return;
        ticks = 0;
        if (!on()) return;
        sendPlayers(null);
        if (Role.main()) sendState();
    }

    /** After a tag changed: the other servers see the new rank in their tab list now, not in 30 seconds. */
    public static void refreshPlayers() {
        if (server != null) sendPlayers(null);
    }

    private static void sendPlayers(UUID without) {
        if (!on()) return;
        JsonArray list = new JsonArray();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.getUUID().equals(without)) continue;
            JsonObject o = new JsonObject();
            o.addProperty("name", p.getGameProfile().getName());
            o.addProperty("uuid", p.getUUID().toString());
            o.addProperty("rank", TabList.rankOf(p));
            o.addProperty("ping", p.connection.latency());
            o.addProperty("dim", p.level().dimension().location().toString());
            Property tex = p.getGameProfile().getProperties().get("textures").stream().findFirst().orElse(null);
            if (tex != null) {
                o.addProperty("skin", tex.value());
                if (tex.signature() != null) o.addProperty("skinSig", tex.signature());
            }
            list.add(o);
        }
        JsonObject m = op("players");
        m.add("list", list);
        bus.send(m);
    }

    /** main only: streamers and the running goal for the side worlds' tab lists. */
    private static void sendState() {
        if (!on() || !Role.main()) return;
        JsonObject d = new JsonObject();
        JsonArray s = new JsonArray();
        try {
            for (SlotData.StreamerEntry e : SlotManager.get().allStreamers()) {
                if (e.granted && e.kind.equals(SlotManager.STREAMER)) s.add(e.name);
            }
        } catch (RuntimeException ignored) {
            // slots not loaded yet
        }
        d.add("streamers", s);
        d.addProperty("goal", TabList.goalLine());
        d.addProperty("stage", de.kronwerke.core.mobs.MobStages.stage());
        try {
            // the village's progress belongs to a season (village/States)
            if (de.kronwerke.core.season.Season.available()) d.addProperty("season", de.kronwerke.core.season.Season.get().number());
        } catch (RuntimeException ignored) {
            // the season is not loaded yet
        }
        try {
            var gm = de.kronwerke.core.goal.GoalManager.get();
            de.kronwerke.core.goal.StageLink.state(d, gm.earnedStages(), gm.progressData().bypassing());
        } catch (RuntimeException ignored) {
            // goals not loaded yet
        }
        d.add("tags", de.kronwerke.core.tab.Tags.toJson());
        JsonObject m = op("send");
        m.addProperty("to", "*");
        m.addProperty("topic", "kw.state");
        m.add("data", d);
        bus.send(m);
    }

    // ---- the tab list ----

    /** Test players per server (de.kronwerke.core.probe.FakePlayers); empty on a real server. */
    private static final Map<String, JsonArray> fake = new HashMap<>();

    /** Test only: shows players as if the server {@code from} had reported them, until an empty list takes them away. */
    public static void fakePlayers(String from, JsonArray list) {
        if (list == null || list.isEmpty()) fake.remove(from);
        else fake.put(from, list);
        setRemote(from, remotes(from, list));
    }

    /** The other servers' names, in the launcher's order. */
    public static List<String> peerNames() {
        return new ArrayList<>(peers.keySet());
    }

    private static JsonArray withFake(String from, JsonArray list) {
        JsonArray extra = fake.get(from);
        if (extra == null) return list;
        JsonArray all = list == null ? new JsonArray() : list.deepCopy();
        all.addAll(extra);
        return all;
    }

    private static List<Remote> remotes(String from, JsonArray list) {
        List<Remote> out = new ArrayList<>();
        if (list == null) return out;
        for (JsonElement e : list) {
            JsonObject o = e.getAsJsonObject();
            try {
                UUID id = UUID.fromString(str(o, "uuid"));
                if (server.getPlayerList().getPlayer(id) != null) continue; // here already, the real entry wins
                out.add(new Remote(id, str(o, "name"), str(o, "rank"), o.has("ping") ? o.get("ping").getAsInt() : 0,
                        str(o, "skin"), str(o, "skinSig"), from, str(o, "dim")));
            } catch (IllegalArgumentException ignored) {
                // no uuid
            }
        }
        return out;
    }

    /** Replaces one server's players in every tab list here. */
    private static void setRemote(String from, List<Remote> now) {
        List<Remote> before = remote.getOrDefault(from, List.of());
        Set<UUID> keep = new HashSet<>();
        for (Remote r : now) keep.add(r.uuid());
        List<UUID> gone = new ArrayList<>();
        for (Remote r : before) {
            if (!keep.contains(r.uuid()) && server.getPlayerList().getPlayer(r.uuid()) == null) gone.add(r.uuid());
        }
        if (now.isEmpty()) remote.remove(from);
        else remote.put(from, new ArrayList<>(now));
        if (!gone.isEmpty()) {
            server.getPlayerList().broadcastAll(new ClientboundPlayerInfoRemovePacket(gone));
            gone.forEach(shown::remove);
        }
        if (!now.isEmpty()) {
            server.getPlayerList().broadcastAll(addPacket(now));
            for (Remote r : now) shown.add(r.uuid());
        }
    }

    private static ClientboundPlayerInfoUpdatePacket addPacket(List<Remote> list) {
        EnumSet<ClientboundPlayerInfoUpdatePacket.Action> actions = EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
                ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY,
                ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME);
        ClientboundPlayerInfoUpdatePacket packet = new ClientboundPlayerInfoUpdatePacket(actions, List.of());
        List<ClientboundPlayerInfoUpdatePacket.Entry> entries = new ArrayList<>();
        for (Remote r : list) {
            GameProfile profile = new GameProfile(r.uuid(), r.name());
            if (!r.skin().isEmpty()) profile.getProperties().put("textures", new Property("textures", r.skin(), r.skinSig().isEmpty() ? null : r.skinSig()));
            Peer peer = peers.get(r.server());
            MutableComponent name = TabList.badge(r.rank()).append(Component.literal(r.name()).withStyle(ChatFormatting.GRAY));
            if (peer != null) name.append(Component.literal(" " + peer.label()).withStyle(s -> s.withColor(TextColor.fromRgb(peer.color()))));
            entries.add(new ClientboundPlayerInfoUpdatePacket.Entry(r.uuid(), profile, true, r.ping(), GameType.SURVIVAL, name, null));
        }
        ((PlayerInfoUpdateAccessor) packet).kronwerke$setEntries(entries);
        return packet;
    }

    // ---- small things ----

    /** The other server's mark in front of its lines: its label in its colour. */
    private static MutableComponent mark(String from) {
        Peer p = peers.get(from);
        String label = p == null ? from : p.label();
        int c = p == null ? 0xAAAAAA : p.color();
        return Component.literal("[" + label + "] ").withStyle(s -> s.withColor(TextColor.fromRgb(c)));
    }

    private static int color(String hex) {
        try {
            return hex.startsWith("#") ? Integer.parseInt(hex.substring(1), 16) : 0xAAAAAA;
        } catch (NumberFormatException e) {
            return 0xAAAAAA;
        }
    }

    private static int num(JsonObject o, String key, int fallback) {
        try {
            return o.has(key) && !o.get(key).isJsonNull() ? Integer.parseInt(o.get(key).getAsString()) : fallback;
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    // ---- for the travel between servers ----

    private static volatile String ownLabel = "";
    private static volatile int ownColor = 0xAAAAAA;
    private static volatile long resetAt;

    public static Peer peer(String name) {
        return peers.get(name);
    }

    /** Every other server of the network the launcher told about. */
    public static List<Peer> peerList() {
        return new ArrayList<>(peers.values());
    }

    /** The first server on the bus with this launcher role, or null. */
    public static Peer peerByRole(String role) {
        for (Peer p : peers.values()) if (p.role().equals(role)) return p;
        return null;
    }

    /** The server a portal leads to: main from a side world, the first side world with the role from main. */
    public static Peer portalTarget() {
        for (Peer p : peers.values()) {
            if (Role.main() ? p.role().equals(KronwerkeConfig.PORTAL_TARGET.get()) : p.role().equals("main")) return p;
        }
        return null;
    }

    public static String ownLabel() {
        return ownLabel.isEmpty() ? Role.server() : ownLabel;
    }

    public static int ownColor() {
        return ownColor;
    }

    /** When this world is reset next (ms), or 0. */
    public static long resetAt() {
        return resetAt;
    }

    /** A message for one mod of the network (or "*"); topic starting with player. needs sync.players. */
    public static void send(String to, String topic, JsonObject data, String id) {
        if (!on()) return;
        JsonObject m = op("send");
        m.addProperty("to", to);
        m.addProperty("topic", topic);
        m.add("data", data);
        if (id != null) m.addProperty("id", id);
        bus.send(m);
    }

    /** Asks the launcher for a backup of this server now (before a season start, say). */
    public static void requestBackup(String why) {
        if (!on()) return;
        JsonObject m = op("backup");
        m.addProperty("reason", why);
        bus.send(m);
    }

    /** Tells the launcher an evacuation could not be done, so it does not reset the world. */
    public static void evacuationFailed(String why) {
        if (!on()) return;
        JsonObject m = op("evacuate_failed");
        m.addProperty("reason", why);
        bus.send(m);
    }

    /** Tells the launcher that every player has left (after an evacuate). */
    public static void evacuated() {
        if (on()) bus.send(op("evacuated"));
    }

    private static JsonObject op(String op) {
        JsonObject m = new JsonObject();
        m.addProperty("op", op);
        return m;
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o == null ? null : o.get(key);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    /** Whether this login was turned away by refuse(): nothing of it may travel anywhere. */
    public static boolean refused(UUID id) {
        return refused.contains(id);
    }

    /**
     * The side world's gate on the login screen, before a player entity exists: a direct join
     * by someone who is not expected never loads a player file, so nothing of it can be sent
     * home (it used to overwrite the player on main with the side world's old copy).
     */
    public static Component refuseLogin(net.minecraft.server.MinecraftServer s, com.mojang.authlib.GameProfile profile) {
        if (Role.main()) return de.kronwerke.core.portal.Travel.holdLogin(profile);
        if (Role.standalone() || KronwerkeConfig.DIRECT_JOIN.get()) return null;
        if (s.getPlayerList().isOp(profile)) return null;
        if (de.kronwerke.core.portal.Travel.expected(profile.getId())) return null;
        KronwerkeCore.LOGGER.info("{} tried to join {} directly; turned away", profile.getName(), Role.server());
        return Text.t("network.direct", "Diese Welt erreichst du nur über kronwerke.net.");
    }

    /** Players who may only arrive through a move: everyone but operators, on a side world. */
    public static boolean refuse(ServerPlayer p) {
        if (Role.main() || Role.standalone() || KronwerkeConfig.DIRECT_JOIN.get() || p.hasPermissions(2)) return false;
        if (p instanceof de.kronwerke.core.loadtest.LoadBot) return false; // the load test's own players
        if (de.kronwerke.core.portal.Travel.expected(p.getUUID())) return false;
        KronwerkeCore.LOGGER.info("{} joined {} directly; sent away", p.getGameProfile().getName(), Role.server());
        refused.add(p.getUUID());
        p.connection.disconnect(Text.t("network.direct", "Diese Welt erreichst du nur über kronwerke.net."));
        return true;
    }
}
