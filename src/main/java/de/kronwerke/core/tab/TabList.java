package de.kronwerke.core.tab;

import de.kronwerke.core.config.KronwerkeConfig;
import de.kronwerke.core.goal.Goal;
import de.kronwerke.core.goal.GoalManager;
import de.kronwerke.core.link.NetworkSync;
import de.kronwerke.core.link.Role;
import de.kronwerke.core.net.TabPayloads;
import de.kronwerke.core.probe.FakePlayers;
import de.kronwerke.core.slot.SlotData;
import de.kronwerke.core.slot.SlotManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Ranks in the tab list, above name tags and in chat, drawn by the Nautical Ranks resource
 * pack the pack ships: owner, admin, streamer and member. The rank is a scoreboard team
 * with the pack's glyph as prefix, so vanilla does the rendering. Streamers are the players
 * with whitelist slots, owners come from the config, admins are the operators. The tab list
 * header carries the season, the footer the running goal and the live TPS, tick time and ping.
 *
 * A client with Core draws the list itself (client/TabOverlay) and gets what it needs for
 * that beside the vanilla list: every player's rank and world, and the lines around the list
 * (net/TabPayloads). The teams and the header stay, for name tags, chat and any client without it.
 */
public final class TabList {
    private static final String[] RANKS = {"owner", "admin", "streamer", "member"};
    /** The Nautical Ranks icon of each automatic rank, see {@link Tags}. */
    private static final String[] ICONS = {"owner", "admin", "twitch", "member"};
    private static final ChatFormatting[] COLOURS = {ChatFormatting.GOLD, ChatFormatting.RED, ChatFormatting.LIGHT_PURPLE, ChatFormatting.WHITE};

    /** The order of the list: the five ranks the server has, then every other tag, members last. */
    private static final List<String> ORDER = List.of("owner", "admin", "partner", "omi", "twitch");

    private static MinecraftServer server;
    private static int ticks;
    /** What the clients last got, so the list only goes out when it changed. */
    private static List<TabPayloads.Entry> sent = List.of();

    private TabList() {
    }

    public static void init(MinecraftServer s) {
        server = s;
        ticks = 0;
        sent = List.of();
        Scoreboard board = s.getScoreboard();
        for (int i = 0; i < RANKS.length; i++) {
            String name = "kw_" + (char) ('a' + i) + "_" + RANKS[i];
            PlayerTeam team = board.getPlayerTeam(name);
            if (team == null) team = board.addPlayerTeam(name);
            team.setPlayerPrefix(Tags.get(ICONS[i]).badge());
            team.setColor(COLOURS[i]);
            team.setDisplayName(Component.literal(RANKS[i]));
        }
        Tags.load();
    }

    /** The rank shown: a tag set by hand with /kwtag, else the automatic rank. */
    public static String rankOf(ServerPlayer player) {
        String tag = Tags.of(player.getUUID());
        return tag != null ? tag : autoRank(player);
    }

    /** owner, admin, streamer or member, from the config, the operator list and the slots. */
    public static String autoRank(ServerPlayer player) {
        String name = player.getGameProfile().getName();
        for (String owner : KronwerkeConfig.OWNERS.get()) {
            if (owner.equalsIgnoreCase(name) || owner.equalsIgnoreCase(player.getUUID().toString())) return "owner"; // a uuid survives a rename
        }
        if (player.hasPermissions(2)) return "admin";
        if (!de.kronwerke.core.link.Role.main()) return de.kronwerke.core.link.NetworkSync.streamer(name) ? "streamer" : "member";
        if (SlotManager.get().isStreamer(player.getUUID())) return "streamer";
        return "member";
    }

    public static void apply(ServerPlayer player) {
        if (server == null) return;
        Scoreboard board = server.getScoreboard();
        PlayerTeam team = teamFor(autoRank(player), Tags.of(player.getUUID()));
        if (team != null && board.getPlayersTeam(player.getScoreboardName()) != team) {
            board.addPlayerToTeam(player.getScoreboardName(), team);
        }
        sendHeader(player);
    }

    /** The scoreboard team of an automatic rank, or of a hand-set tag on a player of that rank. */
    public static PlayerTeam teamFor(String rank, String tag) {
        Scoreboard board = server.getScoreboard();
        for (int i = 0; i < RANKS.length; i++) {
            if (!RANKS[i].equals(rank)) continue;
            // a hand-set tag sorts with the player's automatic rank, so the tab list keeps its order
            return tag == null || Tags.get(tag) == null ? board.getPlayerTeam("kw_" + (char) ('a' + i) + "_" + RANKS[i])
                    : tagTeam(board, "kw_" + (char) ('a' + i) + "_t_" + tag, Tags.get(tag));
        }
        return null;
    }

    private static PlayerTeam tagTeam(Scoreboard board, String name, Tags.Tag tag) {
        PlayerTeam team = board.getPlayerTeam(name);
        if (team == null) {
            team = board.addPlayerTeam(name);
            team.setDisplayName(Component.literal(tag.id()));
        }
        // every change goes out to all players, so only when it differs (this runs every two seconds)
        if (!team.getPlayerPrefix().equals(tag.badge())) team.setPlayerPrefix(tag.badge());
        if (team.getColor() != tag.colour()) team.setColor(tag.colour());
        return team;
    }

    /** After a tag changed: everyone here at once, and the other servers' tab lists. */
    public static void reapply() {
        if (server == null) return;
        server.execute(() -> {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) apply(p);
            de.kronwerke.core.link.NetworkSync.refreshPlayers();
        });
    }

    public static void onJoin(ServerPlayer player) {
        apply(player);
        if (!player.connection.hasChannel(TabPayloads.Players.TYPE)) return;
        PacketDistributor.sendToPlayer(player, new TabPayloads.Players(entries()));
        PacketDistributor.sendToPlayer(player, info());
    }

    /** Where a rank stands in the list, lowest first. */
    public static int order(String rank) {
        if ("streamer".equals(rank)) rank = "twitch";
        int i = ORDER.indexOf(rank);
        if (i >= 0) return i;
        if ("member".equals(rank)) return 999;
        int n = ORDER.size();
        for (String id : Tags.ALL.keySet()) {
            if (id.equals(rank)) return n;
            n++;
        }
        return 998;
    }

    /** The picture of the world a player is in, from the server's role and the dimension there. */
    public static String where(String role, String dim) {
        switch (role) {
            case "nether":
                return "nether";
            case "end":
                return "end";
            case "mining":
                return "mining";
            default:
        }
        return switch (dim) {
            case "minecraft:overworld" -> "overworld";
            case "minecraft:the_nether" -> "nether";
            case "minecraft:the_end" -> "end";
            case "aether:the_aether" -> "aether";
            default -> "other";
        };
    }

    /** Everyone the list shows, here and on the other servers. */
    private static List<TabPayloads.Entry> entries() {
        List<TabPayloads.Entry> out = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            String rank = rankOf(p);
            out.add(new TabPayloads.Entry(p.getUUID(), rank, where(Role.role(), p.level().dimension().location().toString()), order(rank)));
        }
        for (NetworkSync.RemoteTab r : NetworkSync.remoteTab()) {
            out.add(new TabPayloads.Entry(r.uuid(), r.rank(), where(r.role(), r.dim()), order(r.rank())));
        }
        out.addAll(FakePlayers.entries());
        return out;
    }

    private static TabPayloads.Info info() {
        String[] parts = goalLine().split("\\|", 3);
        String id = "", title = "";
        int percent = -1, stage = -1;
        boolean held = false;
        if (parts.length == 3) {
            id = parts[0];
            title = parts[1];
            held = parts[2].equals("held");
            if (Role.main()) {
                Goal g = GoalManager.get().goal(id);
                if (g != null) {
                    percent = (int) Math.round(Math.min(1.0, GoalManager.get().fraction(g)) * 100);
                    stage = GoalManager.get().indexOf(g);
                }
            } else if (parts[2].endsWith("%")) {
                try {
                    percent = Integer.parseInt(parts[2].substring(0, parts[2].length() - 1));
                } catch (NumberFormatException ignored) {
                    // a state this Core does not know
                }
            }
        }
        return new TabPayloads.Info(KronwerkeConfig.TAB_LINE.get(), (float) tps, (float) (server.getAverageTickTimeNanos() / 1e6), id, title, percent, held, stage);
    }

    /** The list to everyone when it changed, the lines around it every time. */
    private static void sync() {
        List<TabPayloads.Entry> now = entries();
        TabPayloads.Players players = now.equals(sent) ? null : new TabPayloads.Players(now);
        sent = now;
        TabPayloads.Info info = info();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (!p.connection.hasChannel(TabPayloads.Players.TYPE)) continue;
            if (players != null) PacketDistributor.sendToPlayer(p, players);
            PacketDistributor.sendToPlayer(p, info);
        }
    }

    public static void onTick(ServerTickEvent.Post event) {
        if (server == null || ++ticks < 40) return;
        ticks = 0;
        long now = System.nanoTime();
        if (windowStart != 0) {
            double seconds = (now - windowStart) / 1e9;
            tps = Math.min(20.0, 40 / seconds);
        }
        windowStart = now;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) apply(p);
        sync();
    }

    /** Ticks per second over the last two seconds, measured, not estimated from tick time. */
    private static double tps = 20.0;
    private static long windowStart;

    /**
     * The live server state for everyone, so a player who lags can see whether it is the server
     * or their own connection: TPS, how long a tick takes, and their own ping.
     */
    private static MutableComponent health(ServerPlayer player) {
        double mspt = server.getAverageTickTimeNanos() / 1e6;
        ChatFormatting tpsColour = tps >= 19.5 ? ChatFormatting.GREEN : tps >= 17 ? ChatFormatting.YELLOW : ChatFormatting.RED;
        ChatFormatting msptColour = mspt <= 40 ? ChatFormatting.GREEN : mspt <= 50 ? ChatFormatting.YELLOW : ChatFormatting.RED;
        int ping = player.connection.latency();
        ChatFormatting pingColour = ping <= 80 ? ChatFormatting.GREEN : ping <= 200 ? ChatFormatting.YELLOW : ChatFormatting.RED;
        return Component.literal("TPS ").withStyle(ChatFormatting.GRAY)
                .append(Component.literal(String.format(Locale.ROOT, "%.1f", tps)).withStyle(tpsColour))
                .append(Component.literal("   Tick ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(String.format(Locale.ROOT, "%.0f ms", mspt)).withStyle(msptColour))
                .append(Component.literal("   Ping ").withStyle(ChatFormatting.GRAY))
                .append(Component.literal(ping + " ms").withStyle(pingColour));
    }

    /** A rank's or tag's icon, for names that are not on a team here (other servers, network chat). */
    public static MutableComponent badge(String rank) {
        if ("streamer".equals(rank)) rank = "twitch";
        Tags.Tag t = Tags.get(rank);
        return (t != null ? t : Tags.get("member")).badge();
    }

    /** The running goal as one line ("id|title|state", state "held" or a percentage), or empty. main only; side worlds get it from main. */
    public static String goalLine() {
        if (!de.kronwerke.core.link.Role.main()) return de.kronwerke.core.link.NetworkSync.goalLine();
        List<Goal> active = GoalManager.get().activeGoals();
        if (active.isEmpty()) return "";
        Goal g = active.get(0);
        double f = GoalManager.get().fraction(g);
        String state = GoalManager.get().isHeld(g) ? "held" : String.format(Locale.ROOT, "%d%%", Math.round(f * 100));
        return g.id() + "|" + g.title() + "|" + state;
    }

    private static void sendHeader(ServerPlayer player) {
        MutableComponent header = Component.literal(de.kronwerke.core.config.KronwerkeConfig.SEASON_NAME.get()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
                .append(Component.literal("\n" + KronwerkeConfig.TAB_LINE.get()).withStyle(ChatFormatting.GRAY));
        MutableComponent footer = Component.empty();
        String goal = goalLine();
        String[] parts = goal.split("\\|", 3);
        if (parts.length == 3) {
            Component state = parts[2].equals("held") ? de.kronwerke.core.Text.t("goal.state.held", "wartet auf das Event") : Component.literal(parts[2]);
            footer.append(de.kronwerke.core.Text.t("goal." + parts[0] + ".title", parts[1]).withStyle(ChatFormatting.GOLD))
                    .append(Component.literal("  ").append(state).withStyle(ChatFormatting.WHITE))
                    .append(Component.literal("\n"));
        }
        int here = server.getPlayerList().getPlayerCount() + de.kronwerke.core.probe.FakePlayers.here(), elsewhere = de.kronwerke.core.link.NetworkSync.remoteCount();
        footer.append((elsewhere > 0 ? de.kronwerke.core.Text.t("tab.online_here", "%s online, %s hier", here + elsewhere, here)
                        : de.kronwerke.core.Text.t("tab.online", "%s online", here)).withStyle(ChatFormatting.GRAY))
                .append(Component.literal(de.kronwerke.core.link.Role.main() ? "   /kw   /kw goals" : "").withStyle(ChatFormatting.DARK_GRAY));
        long reset = de.kronwerke.core.link.NetworkSync.resetAt();
        if (!de.kronwerke.core.link.Role.main() && reset > System.currentTimeMillis()) {
            long min = (reset - System.currentTimeMillis()) / 60_000;
            String left = min >= 1440 ? (min / 1440) + " d " + (min % 1440) / 60 + " h" : min >= 60 ? (min / 60) + " h " + (min % 60) + " min" : min + " min";
            footer.append(Component.literal("\n").append(de.kronwerke.core.Text.t("network.reset_in", "Diese Welt wird zurückgesetzt in %s", left)
                    .withStyle(min < 60 ? ChatFormatting.RED : ChatFormatting.YELLOW)));
        }
        footer.append(Component.literal("\n")).append(health(player));
        player.connection.send(new ClientboundTabListPacket(header, footer));
    }
}
