package de.kronwerke.core.probe;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import de.kronwerke.core.link.NetworkSync;
import de.kronwerke.core.link.Role;
import de.kronwerke.core.net.TabPayloads;
import de.kronwerke.core.mixin.PlayerInfoUpdateAccessor;
import de.kronwerke.core.tab.TabList;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Test players for the tab list, so a full server can be looked at without forty accounts:
 * {@code /kwfake <count> [elsewhere]} and {@code /kwfake clear}. Only on a server started
 * with {@code -Dkronwerke.fake=true}; without it the command does not exist.
 *
 * The players exist in the tab list alone. Those "here" reach the client exactly as a real
 * player does (an entry without a display name, and the name on its rank's scoreboard team);
 * those "elsewhere" go through the same path as the players another server reports.
 */
public final class FakePlayers {
    public static final boolean ON = Boolean.getBoolean("kronwerke.fake");

    /** Short and long, with digits and underscores: what a real list is made of. */
    private static final String[] NAMES = {
            "Mira", "Tobsen", "xLumi", "Kato_", "FrauHolle", "Brombeer", "NachtEule", "Pixelpaul", "Zwergenkoenig", "Lia",
            "MaxMustermann01", "Schraubenzieher_", "Okan", "DerEchteHannes", "Juli", "Kupferkessel", "Wolke7", "Funkenflug", "Rex", "MoosMarie",
            "Zahnrad", "Eisenherz", "TeeTrinkerin", "Bolle", "Sternenstaub", "Kiesel", "Dampfhammer", "Fynn_HD", "Glimmer", "RostigerRitter",
            "Yuna", "Ambossklang", "Pfeffi", "LangerNameMit16Z", "Quarz", "Hefezopf", "Nordlicht", "Tick", "Wurzelwerk", "Kabeljau",
            "Zimt", "Bernstein", "Uhrmacher", "Flocke", "Graphit", "Lotte_", "Kranich", "ii_Sven_ii", "Morgentau", "Bit"};

    /** Automatic rank and hand-set tag (or null), repeated over the names: the five ranks the server has, members most. */
    private static final String[][] ROLES = {
            {"owner", null}, {"streamer", null}, {"member", null}, {"member", null}, {"streamer", null}, {"member", null}, {"member", "partner"}, {"member", null},
            {"streamer", null}, {"member", null}, {"owner", null}, {"member", "omi"}, {"member", null}, {"streamer", null}, {"member", null}, {"member", null},
            {"streamer", null}, {"member", "partner"}, {"member", null}, {"member", null}, {"streamer", null}, {"member", null}, {"member", null}, {"streamer", null},
            {"member", "omi"}, {"member", null}, {"streamer", null}, {"member", null}, {"member", null}, {"member", "partner"}, {"streamer", null}, {"member", null},
            {"member", null}, {"streamer", null}, {"member", null}, {"member", null}, {"streamer", null}, {"member", null}, {"member", null}, {"member", null}};

    /** The dimension a test player here stands in: most in the overworld, some elsewhere. */
    private static final String[] DIMS = {"minecraft:overworld", "minecraft:overworld", "minecraft:overworld", "minecraft:overworld", "aether:the_aether",
            "minecraft:overworld", "minecraft:overworld", "minecraft:overworld", "twilightforest:twilight_forest", "minecraft:overworld", "minecraft:overworld"};

    private static final int[] PINGS = {8, 14, 21, 27, 33, 38, 45, 52, 61, 74, 88, 103, 131, 164, 212, 268, 340, 512};

    private record Fake(UUID uuid, String name, String rank, String tag, int ping, String dim) {}

    private static final Map<UUID, Fake> here = new LinkedHashMap<>();
    private static final List<String> elsewhere = new ArrayList<>();

    private FakePlayers() {
    }

    /** How many test players count as being on this server. */
    public static int here() {
        return here.size();
    }

    /** The test players here, as the tab list tells the clients about a player. */
    public static List<TabPayloads.Entry> entries() {
        List<TabPayloads.Entry> out = new ArrayList<>();
        for (Fake f : here.values()) {
            String rank = f.tag() != null ? f.tag() : f.rank();
            out.add(new TabPayloads.Entry(f.uuid(), rank, TabList.where(Role.role(), f.dim()), TabList.order(rank)));
        }
        return out;
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        if (!ON) return;
        d.register(Commands.literal("kwfake").requires(s -> s.hasPermission(2))
                .then(Commands.literal("clear").executes(c -> {
                    clear(c.getSource().getServer());
                    c.getSource().sendSuccess(() -> Component.literal("Test players removed"), false);
                    return 1;
                }))
                .then(Commands.argument("count", IntegerArgumentType.integer(1, 200))
                        .executes(c -> fill(c.getSource(), IntegerArgumentType.getInteger(c, "count"), 0))
                        .then(Commands.argument("elsewhere", IntegerArgumentType.integer(0, 200))
                                .executes(c -> fill(c.getSource(), IntegerArgumentType.getInteger(c, "count"), IntegerArgumentType.getInteger(c, "elsewhere"))))));
    }

    private static Fake fake(int i) {
        String name = i < NAMES.length ? NAMES[i] : NAMES[i % NAMES.length].substring(0, Math.min(12, NAMES[i % NAMES.length].length())) + "_" + i / NAMES.length;
        String[] role = ROLES[i % ROLES.length];
        return new Fake(UUID.nameUUIDFromBytes(("kwfake:" + name).getBytes(StandardCharsets.UTF_8)), name, role[0], role[1], PINGS[(i * 7) % PINGS.length], DIMS[i % DIMS.length]);
    }

    /** {@code count} test players, the last {@code away} of them spread over the other servers. */
    private static int fill(CommandSourceStack source, int count, int away) {
        MinecraftServer server = source.getServer();
        clear(server);
        List<String> peers = NetworkSync.peerNames();
        if (peers.isEmpty()) away = 0;
        away = Math.min(away, count);
        Scoreboard board = server.getScoreboard();
        List<ClientboundPlayerInfoUpdatePacket.Entry> entries = new ArrayList<>();
        for (int i = 0; i < count - away; i++) {
            Fake f = fake(i);
            here.put(f.uuid(), f);
            entries.add(new ClientboundPlayerInfoUpdatePacket.Entry(f.uuid(), new GameProfile(f.uuid(), f.name()), true, f.ping(), GameType.SURVIVAL, null, null));
            PlayerTeam team = TabList.teamFor(f.rank(), f.tag());
            if (team != null) board.addPlayerToTeam(f.name(), team);
        }
        if (!entries.isEmpty()) {
            ClientboundPlayerInfoUpdatePacket packet = new ClientboundPlayerInfoUpdatePacket(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.ADD_PLAYER,
                    ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED, ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LATENCY,
                    ClientboundPlayerInfoUpdatePacket.Action.UPDATE_GAME_MODE), List.of());
            ((PlayerInfoUpdateAccessor) packet).kronwerke$setEntries(entries);
            server.getPlayerList().broadcastAll(packet);
        }
        Map<String, JsonArray> lists = new LinkedHashMap<>();
        for (int i = count - away; i < count; i++) {
            Fake f = fake(i);
            JsonObject o = new JsonObject();
            o.addProperty("name", f.name());
            o.addProperty("uuid", f.uuid().toString());
            o.addProperty("rank", f.tag() != null ? f.tag() : f.rank());
            o.addProperty("ping", f.ping());
            lists.computeIfAbsent(peers.get(i % peers.size()), k -> new JsonArray()).add(o);
        }
        for (var e : lists.entrySet()) {
            NetworkSync.fakePlayers(e.getKey(), e.getValue());
            elsewhere.add(e.getKey());
        }
        int there = away;
        source.sendSuccess(() -> Component.literal(here.size() + " test players here, " + there + " elsewhere"), false);
        return count;
    }

    private static void clear(MinecraftServer server) {
        Scoreboard board = server.getScoreboard();
        for (Fake f : here.values()) {
            PlayerTeam team = board.getPlayersTeam(f.name());
            if (team != null) board.removePlayerFromTeam(f.name(), team);
        }
        if (!here.isEmpty()) server.getPlayerList().broadcastAll(new ClientboundPlayerInfoRemovePacket(new ArrayList<>(here.keySet())));
        here.clear();
        for (String from : elsewhere) NetworkSync.fakePlayers(from, null);
        elsewhere.clear();
    }
}
