package de.kronwerke.core.event;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import de.kronwerke.core.config.KronwerkeConfig;
import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Hunt.Runner;
import de.kronwerke.core.event.logic.Walk;
import de.kronwerke.core.loadtest.LoadBot;
import de.kronwerke.core.loadtest.LoadTest;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundDisguisedChatPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerChatPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.LecternMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Players for a test of the hunt that are played through text (/kw play, docs/EVENT.md): a
 * server side player without a game, steered by whoever sends the commands (one agent each),
 * who knows only what a player knows. look tells what the player perceives (the corner of the
 * screen, the book, the boss bar, the lines, titles and voices since the last look, the map
 * from above, the things in sight, the inventory); the actions are what a player does with
 * mouse and keys (walk, look, use, take, put, drop, the item frames, /jagd), each through the
 * same path the game takes for a player's packet, so the hunt and its puzzles cannot tell the
 * difference. Unlike the stand-ins of EventBots they solve nothing by themselves.
 */
public final class EventPlay {
    /** One line a player saw or heard. */
    private record Msg(long at, String kind, String text) {
    }

    /** What is kept for a played player beside its game object. */
    static final class Bot {
        final UUID id;
        final String name;
        LoadBot entity;
        final Deque<Msg> inbox = new ArrayDeque<>();
        int dropped;
        /** The subtitle that came before its title, and when. */
        String subtitle;
        long subtitleAt;
        /** What each thing in sight looked like at the last look, to tell what changed. */
        final Map<String, String> seen = new HashMap<>();
        /** A teleport of the server not yet confirmed, as a client confirms it on its next tick. */
        volatile int teleport = -1;
        int sequence;
        // walking
        List<int[]> path;
        int step, stall, ticks, limit, jump;
        double best;
        Vec3 last;
        Level lastLevel;
        /** The container opened with use, while it is open. */
        BlockPos openAt;

        Bot(UUID id, String name) {
            this.id = id;
            this.name = name;
        }

        void note(String kind, String text) {
            synchronized (inbox) {
                inbox.add(new Msg(System.currentTimeMillis(), kind, text));
                while (inbox.size() > 60) {
                    inbox.poll();
                    dropped++;
                }
            }
        }

        void stop(String why) {
            path = null;
            if (why != null) note("Gehen", why);
        }
    }

    private static final Map<UUID, Bot> bots = new LinkedHashMap<>();
    /** Names whose bot is being made: its login already counts as a participant's. */
    private static final Set<UUID> joining = new HashSet<>();
    private static final int LOOK = 1200, LOOK_ALL = 3500, NEAR = 6, FAR = 16;
    /** How far a player reaches: blocks and entities, as the game's defaults. */
    private static final double REACH_BLOCK = 4.5, REACH_ENTITY = 3.0;

    private EventPlay() {
    }

    static boolean is(ServerPlayer p) {
        return bots.containsKey(p.getUUID()) || joining.contains(p.getUUID());
    }

    /** The hunt starts anew: nothing old is told, nobody walks on. */
    static void reset() {
        for (Bot b : bots.values()) {
            synchronized (b.inbox) {
                b.inbox.clear();
                b.dropped = 0;
            }
            b.seen.clear();
            b.path = null;
        }
    }

    /** Every played player leaves (the server stops). */
    static int clear(MinecraftServer server) {
        List<Bot> all = new ArrayList<>(bots.values());
        bots.clear();
        for (Bot b : all) if (b.entity != null) LoadTest.remove(server, b.entity);
        return all.size();
    }

    // ---- the commands ----

    public static LiteralArgumentBuilder<CommandSourceStack> node() {
        return Commands.literal("play").requires(s -> s.hasPermission(2) && (KronwerkeConfig.TEST_COMMANDS.get() || de.kronwerke.core.link.Role.standalone()))
                .then(Commands.literal("list").executes(EventPlay::list))
                .then(Commands.literal("join").then(Commands.argument("name", StringArgumentType.word()).executes(EventPlay::join)))
                .then(Commands.literal("leave").then(Commands.argument("name", StringArgumentType.word()).executes(EventPlay::leave)))
                .then(Commands.argument("name", StringArgumentType.word())
                        .then(Commands.literal("look").executes(c -> look(c, ""))
                                .then(Commands.literal("map").executes(c -> look(c, "map")))
                                .then(Commands.literal("all").executes(c -> look(c, "all"))))
                        .then(Commands.literal("book").executes(c -> act(c, (b, p) -> PlayView.book(EventMode.view(p)), false)))
                        .then(Commands.literal("walk")
                                // walk x z, or walk x y z
                                .then(Commands.argument("x", DoubleArgumentType.doubleArg()).then(Commands.argument("b", DoubleArgumentType.doubleArg())
                                        .executes(c -> act(c, (b, p) -> walk(b, p, d(c, "x"), Double.NaN, d(c, "b")), true))
                                        .then(Commands.argument("c", DoubleArgumentType.doubleArg())
                                                .executes(c -> act(c, (b, p) -> walk(b, p, d(c, "x"), d(c, "b"), d(c, "c")), true))))))
                        .then(Commands.literal("turn").then(Commands.argument("yaw", FloatArgumentType.floatArg())
                                .executes(c -> act(c, (b, p) -> turn(p, FloatArgumentType.getFloat(c, "yaw"), p.getXRot()), true))
                                .then(Commands.argument("pitch", FloatArgumentType.floatArg(-90, 90))
                                        .executes(c -> act(c, (b, p) -> turn(p, FloatArgumentType.getFloat(c, "yaw"), FloatArgumentType.getFloat(c, "pitch")), true)))))
                        .then(Commands.literal("face").then(xyz(c -> act(c, (b, p) -> face(p, new Vec3(i(c, "x") + 0.5, i(c, "y") + 0.5, i(c, "z") + 0.5)), true))))
                        .then(Commands.literal("use").then(xyz(c -> act(c, (b, p) -> use(b, p, new BlockPos(i(c, "x"), i(c, "y"), i(c, "z"))), true))))
                        .then(Commands.literal("take").then(Commands.argument("slot", IntegerArgumentType.integer(1, 200))
                                .executes(c -> act(c, (b, p) -> take(p, i(c, "slot"), -1), true))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 64)).executes(c -> act(c, (b, p) -> take(p, i(c, "slot"), i(c, "count")), true)))))
                        .then(Commands.literal("put").then(Commands.argument("slot", IntegerArgumentType.integer(1, 36))
                                .executes(c -> act(c, (b, p) -> put(p, i(c, "slot"), -1), true))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 64)).executes(c -> act(c, (b, p) -> put(p, i(c, "slot"), i(c, "count")), true)))))
                        .then(Commands.literal("close").executes(c -> act(c, (b, p) -> close(b, p), true)))
                        .then(Commands.literal("frame").then(xyz(c -> act(c, (b, p) -> frame(b, p, new BlockPos(i(c, "x"), i(c, "y"), i(c, "z")), false), true))))
                        .then(Commands.literal("frame-take").then(xyz(c -> act(c, (b, p) -> frame(b, p, new BlockPos(i(c, "x"), i(c, "y"), i(c, "z")), true), true))))
                        .then(Commands.literal("hold").then(Commands.argument("slot", IntegerArgumentType.integer(1, 9)).executes(c -> act(c, (b, p) -> hold(p, i(c, "slot")), true))))
                        .then(Commands.literal("drop").executes(c -> act(c, (b, p) -> drop(p, 1), true))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 64)).executes(c -> act(c, (b, p) -> drop(p, i(c, "count")), true))))
                        .then(Commands.literal("pickup").executes(c -> act(c, EventPlay::pickup, true)))
                        .then(Commands.literal("stand").executes(c -> act(c, (b, p) -> {
                            b.path = null;
                            return "Du stehst still.";
                        }, true)))
                        .then(Commands.literal("jump").executes(c -> act(c, (b, p) -> {
                            b.jump = 3;
                            return "Du springst.";
                        }, true)))
                        .then(Commands.literal("answer").then(Commands.argument("text", StringArgumentType.greedyString())
                                .executes(c -> act(c, (b, p) -> command(p, "jagd antwort " + StringArgumentType.getString(c, "text"), "Antwort gegeben."), true))))
                        .then(Commands.literal("hint").executes(c -> act(c, (b, p) -> command(p, "jagd tipp", "Tipp angefragt."), true)))
                        .then(Commands.literal("say").then(Commands.argument("text", StringArgumentType.greedyString())
                                .executes(c -> act(c, (b, p) -> say(b, p, StringArgumentType.getString(c, "text")), true)))));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> xyz(com.mojang.brigadier.Command<CommandSourceStack> run) {
        return Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("y", IntegerArgumentType.integer())
                .then(Commands.argument("z", IntegerArgumentType.integer()).executes(run)));
    }

    private static double d(CommandContext<CommandSourceStack> c, String n) {
        return DoubleArgumentType.getDouble(c, n);
    }

    private static int i(CommandContext<CommandSourceStack> c, String n) {
        return IntegerArgumentType.getInteger(c, n);
    }

    private static int reply(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendSuccess(() -> Component.literal(text), false);
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> c, String text) {
        c.getSource().sendFailure(Component.literal(text));
        return 0;
    }

    private interface Action {
        String run(Bot b, ServerPlayer p);
    }

    /** The bot of the name, or null with the reason sent. */
    private static Bot bot(CommandContext<CommandSourceStack> c) {
        String name = StringArgumentType.getString(c, "name");
        for (Bot b : bots.values()) {
            if (!b.name.equalsIgnoreCase(name)) continue;
            if (b.entity == null || b.entity.isRemoved()) {
                fail(c, name + " ist nicht mehr im Spiel. /kw play join " + b.name);
                return null;
            }
            return b;
        }
        fail(c, "Keinen Spieler " + name + " gibt es hier. /kw play join " + name);
        return null;
    }

    /** Runs an action and answers with its result, the news since the last call and, with brief, a line of where the player is now. */
    private static int act(CommandContext<CommandSourceStack> c, Action a, boolean brief) {
        Bot b = bot(c);
        if (b == null) return 0;
        String result;
        try {
            result = a.run(b, b.entity);
        } catch (RuntimeException e) {
            de.kronwerke.core.KronwerkeCore.LOGGER.warn("play: {} failed: {}", b.name, e.toString());
            result = "Das ging nicht (" + e.getClass().getSimpleName() + ").";
        }
        StringBuilder out = new StringBuilder(result);
        if (brief) out.append('\n').append(brief(b, b.entity));
        String news = news(b, 6);
        if (!news.isEmpty()) out.append('\n').append(news);
        return reply(c, out.toString());
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        if (bots.isEmpty()) return reply(c, "Keine gespielten Spieler. /kw play join <name>");
        StringBuilder b = new StringBuilder(bots.size() + " gespielte Spieler:");
        for (Bot x : bots.values()) {
            ServerPlayer p = x.entity;
            b.append("\n  ").append(x.name);
            if (p == null || p.isRemoved()) {
                b.append(": weg");
                continue;
            }
            String state = EventMode.stateOf(p.getUUID());
            b.append(": ").append(state.isEmpty() ? "nicht in der Jagd" : state).append(", ").append(PlayView.at(p.getBlockX(), p.getBlockY(), p.getBlockZ()));
        }
        return reply(c, b.toString());
    }

    private static int join(CommandContext<CommandSourceStack> c) {
        String name = StringArgumentType.getString(c, "name");
        if (!name.matches("[A-Za-z0-9_]{3,16}")) return fail(c, "Ein Name hat 3 bis 16 Buchstaben, Ziffern oder _.");
        if (!EventMode.on()) return fail(c, "Keine Jagd auf diesem Server (kronwerke/event/event.json fehlt).");
        EventData.Pos lobby = EventMode.hunt().rules().lobby();
        if (lobby == null) return fail(c, "Die Lobby ist nicht gesetzt (/kw event lobby here).");
        MinecraftServer server = c.getSource().getServer();
        for (Bot b : bots.values()) {
            if (b.name.equalsIgnoreCase(name) && b.entity != null && !b.entity.isRemoved()) return reply(c, b.name + " ist schon im Spiel.\n" + brief(b, b.entity));
        }
        ServerPlayer other = server.getPlayerList().getPlayerByName(name);
        if (other != null) return fail(c, name + " ist ein Spieler mit eigenem Spiel.");
        ServerLevel level = EventTrains.level(server, lobby.dim());
        if (level == null) return fail(c, "Die Welt der Lobby (" + lobby.dim() + ") gibt es nicht.");
        UUID id = net.minecraft.core.UUIDUtil.createOfflinePlayerUUID(name);
        Bot b = new Bot(id, name);
        // a few steps apart, like people who just came in
        java.util.Random random = new java.util.Random();
        double x = lobby.x() + random.nextDouble() * 3 - 1.5, z = lobby.z() + random.nextDouble() * 3 - 1.5;
        joining.add(id);
        try {
            bots.put(id, b);
            b.entity = LoadTest.player(server, level, name, x, lobby.y(), z, random.nextFloat() * 360 - 180, EventPlay::tick, packet -> heard(b, packet));
        } catch (RuntimeException e) {
            bots.remove(id);
            de.kronwerke.core.KronwerkeCore.LOGGER.warn("play: {} could not join: {}", name, e.toString());
            return fail(c, name + " konnte nicht beitreten: " + e);
        } finally {
            joining.remove(id);
        }
        return reply(c, name + " ist im Spiel.\n" + brief(b, b.entity) + "\n" + news(b, 6));
    }

    private static int leave(CommandContext<CommandSourceStack> c) {
        Bot b = bot(c);
        if (b == null) return 0;
        bots.remove(b.id);
        LoadTest.remove(c.getSource().getServer(), b.entity);
        return reply(c, b.name + " hat das Spiel verlassen.");
    }

    // ---- what the player perceives ----

    /** What the server sent the player's game: lines, titles, the bar over the hotbar, chat; a teleport to confirm. */
    private static void heard(Bot b, Packet<?> packet) {
        try {
            if (packet instanceof ClientboundSystemChatPacket c) b.note(c.overlay() ? "Leiste" : "Chat", PlayView.de(c.content()));
            else if (packet instanceof ClientboundSetActionBarTextPacket a) b.note("Leiste", PlayView.de(a.text()));
            else if (packet instanceof ClientboundSetSubtitleTextPacket s) {
                b.subtitle = PlayView.de(s.text());
                b.subtitleAt = System.currentTimeMillis();
            } else if (packet instanceof ClientboundSetTitleTextPacket t) {
                String sub = b.subtitle != null && System.currentTimeMillis() - b.subtitleAt < 1000 ? b.subtitle : "";
                b.subtitle = null;
                b.note("Titel", PlayView.de(t.text()) + (sub.isEmpty() ? "" : " / " + sub));
            } else if (packet instanceof ClientboundPlayerChatPacket pc) {
                MinecraftServer server = EventMode.server();
                ServerPlayer from = server == null ? null : server.getPlayerList().getPlayer(pc.sender());
                Component text = pc.unsignedContent() != null ? pc.unsignedContent() : Component.literal(pc.body().content());
                b.note("Chat", "<" + (from == null ? "?" : from.getGameProfile().getName()) + "> " + PlayView.de(text));
            } else if (packet instanceof ClientboundDisguisedChatPacket dc) {
                b.note("Chat", "<" + PlayView.de(dc.chatType().name()) + "> " + PlayView.de(dc.message()));
            } else if (packet instanceof ClientboundPlayerPositionPacket pp) {
                b.teleport = pp.getId();
            }
        } catch (RuntimeException e) {
            de.kronwerke.core.KronwerkeCore.LOGGER.debug("play: a packet for {} did not read: {}", b.name, e.toString());
        }
    }

    /** The lines since the last call, oldest first, each with how long ago; taken out of the inbox. */
    private static String news(Bot b, int max) {
        List<Msg> all;
        int dropped;
        synchronized (b.inbox) {
            all = new ArrayList<>(b.inbox);
            b.inbox.clear();
            dropped = b.dropped;
            b.dropped = 0;
        }
        if (all.isEmpty() && dropped == 0) return "";
        long now = System.currentTimeMillis();
        StringBuilder out = new StringBuilder("Neu:");
        int skip = Math.max(0, all.size() - max);
        if (skip + dropped > 0) out.append(" (").append(skip + dropped).append(" ältere ausgelassen)");
        for (Msg m : all.subList(skip, all.size())) {
            String text = m.text.replace('\n', ' ').strip();
            if (text.length() > 300) text = text.substring(0, 297) + "...";
            out.append("\n  vor ").append(Math.max(0, (now - m.at) / 1000)).append(" s, ").append(m.kind).append(": ").append(text);
        }
        return out.toString();
    }

    /** One line: where, which way, what to do now. */
    private static String brief(Bot b, ServerPlayer p) {
        JsonObject v = EventMode.view(p);
        List<String> hud = PlayView.hud(v);
        StringBuilder s = new StringBuilder(PlayView.place(p, v)).append(", ").append(PlayView.at(p.getBlockX(), (int) Math.floor(p.getY() + 0.01), p.getBlockZ()))
                .append(", Blick ").append(PlayView.facing(p.getYRot()));
        String car = PlayView.car(p);
        if (!car.isEmpty()) s.append(", ").append(car);
        if (b.path != null) s.append(", gehst noch etwa ").append(seconds(b, p)).append(" s");
        if (!hud.isEmpty()) s.append(" | ").append(String.join(". ", hud.subList(0, Math.min(hud.size(), 4))));
        return s.toString();
    }

    private static int look(CommandContext<CommandSourceStack> c, String mode) {
        Bot b = bot(c);
        if (b == null) return 0;
        ServerPlayer p = b.entity;
        JsonObject v = EventMode.view(p);
        StringBuilder out = new StringBuilder();
        out.append("Du: ").append(PlayView.place(p, v)).append(", ").append(PlayView.at(p.getBlockX(), (int) Math.floor(p.getY() + 0.01), p.getBlockZ()))
                .append(", Blick ").append(PlayView.facing(p.getYRot())).append(" (").append(Math.round(Mth.wrapDegrees(p.getYRot()))).append(')');
        String car = PlayView.car(p);
        if (!car.isEmpty()) out.append(", ").append(car);
        if (b.path != null) out.append(", gehst noch etwa ").append(seconds(b, p)).append(" s");
        List<String> hud = PlayView.hud(v);
        if (!hud.isEmpty()) out.append("\nEcke: ").append(String.join(". ", hud));
        Component bar = EventMode.barName(p);
        if (bar != null) out.append("\nLeiste oben: ").append(PlayView.de(bar));
        String open = PlayView.container(p);
        if (!open.isEmpty()) out.append('\n').append(open);
        String news = news(b, mode.equals("all") ? 20 : 8);
        if (!news.isEmpty()) out.append('\n').append(news);
        if (mode.equals("map")) out.append('\n').append(PlayView.map(p, 12));
        int budget = mode.equals("all") ? LOOK_ALL : mode.equals("map") ? LOOK_ALL : LOOK;
        String inv = PlayView.inventory(p);
        // the things in sight: all of them, or the near ones and those that changed since the last look
        List<PlayView.Thing> things = PlayView.things(p, FAR, b.openAt);
        Map<String, String> before = new HashMap<>(b.seen);
        b.seen.clear();
        for (PlayView.Thing t : things) b.seen.put(t.key(), t.what());
        List<String> shown = new ArrayList<>();
        int more = 0;
        int room = budget - out.length() - inv.length() - 40;
        for (PlayView.Thing t : things) {
            String was = before.get(t.key());
            boolean changed = was != null && !was.equals(t.what());
            boolean want = mode.equals("all") || t.dist() <= NEAR + 1 || changed;
            if (!want) {
                more++;
                continue;
            }
            String line = (changed ? "jetzt " : "") + t.line();
            if (room - line.length() - 3 < 0) {
                more++;
                continue;
            }
            room -= line.length() + 3;
            shown.add(line);
        }
        if (!mode.equals("map")) {
            out.append(mode.equals("all") ? "\nIn Sicht (bis " + FAR + " Blöcke):" : "\nNah:");
            if (shown.isEmpty()) out.append(" nichts Besonderes");
            for (String s : shown) out.append("\n  ").append(s);
            if (more > 0) out.append("\n  (").append(more).append(" weitere in Sicht: look all)");
        }
        out.append('\n').append(inv);
        return reply(c, out.toString());
    }

    // ---- moving ----

    private static long seconds(Bot b, ServerPlayer p) {
        if (b.path == null) return 0;
        double len = 0;
        Vec3 at = p.position();
        for (int k = b.step; k < b.path.size(); k++) {
            int[] w = b.path.get(k);
            len += Math.hypot(w[0] + 0.5 - at.x, w[2] + 0.5 - at.z);
            at = new Vec3(w[0] + 0.5, w[1], w[2] + 0.5);
        }
        return Math.max(1, Math.round(len / 4.3));
    }

    private static String walk(Bot b, ServerPlayer p, double x, double y, double z) {
        boolean hasY = !Double.isNaN(y);
        int sx = p.getBlockX(), sy = (int) Math.floor(p.getY() + 0.01), sz = p.getBlockZ();
        int tx = Mth.floor(x), tz = Mth.floor(z), ty = hasY ? Mth.floor(y) : sy;
        if (Math.abs(tx - sx) > 48 || Math.abs(tz - sz) > 48) return "Zu weit für einen Gang (höchstens 48 Blöcke). Geh in Etappen.";
        List<int[]> path = Walk.path(PlayView.ground(p.serverLevel()), sx, sy, sz, tx, ty, tz, hasY, 48, 40_000);
        if (path == null) return "Kein Weg dorthin.";
        if (path.isEmpty()) return "Du bist schon da.";
        b.path = path;
        b.step = 0;
        b.stall = 0;
        b.ticks = 0;
        b.best = Double.MAX_VALUE;
        b.limit = path.size() * 20 + 100;
        int[] end = path.get(path.size() - 1);
        return "Läuft, etwa " + seconds(b, p) + " Sekunden, bis " + PlayView.at(end[0], end[1], end[2]) + ".";
    }

    /** Every tick, before the player's own: a confirmed teleport, the next step of a walk. */
    private static void tick(LoadBot e) {
        Bot b = bots.get(e.getUUID());
        if (b == null) return;
        int tp = b.teleport;
        if (tp >= 0) {
            b.teleport = -1;
            e.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(tp));
        }
        Vec3 pos = e.position();
        boolean moved = b.last != null && (e.level() != b.lastLevel || pos.distanceToSqr(b.last) > 9);
        b.last = pos;
        b.lastLevel = e.level();
        if (moved && b.path != null) b.stop("Du wurdest woanders hingebracht, der Gang ist abgebrochen.");
        if (b.openAt != null && e.containerMenu == e.inventoryMenu) b.openAt = null;
        e.xxa = 0;
        e.zza = 0;
        if (b.path == null) {
            e.setJumping(b.jump > 0);
            if (b.jump > 0) b.jump--;
            if (e.tickCount % 20 == 0) e.serverLevel().getChunkSource().move(e);
            return;
        }
        int[] w = b.path.get(b.step);
        boolean last = b.step == b.path.size() - 1;
        double dx = w[0] + 0.5 - e.getX(), dz = w[2] + 0.5 - e.getZ(), dist = Math.hypot(dx, dz);
        boolean level = Math.abs(e.getY() - w[1]) < 0.9;
        if (dist < (last ? 0.25 : 0.45) && level) {
            b.step++;
            b.stall = 0;
            b.best = Double.MAX_VALUE;
            if (b.step >= b.path.size()) {
                b.stop("Angekommen bei " + PlayView.at(e.getBlockX(), (int) Math.floor(e.getY() + 0.01), e.getBlockZ()) + ".");
                e.setJumping(false);
                return;
            }
            w = b.path.get(b.step);
            last = b.step == b.path.size() - 1;
            dx = w[0] + 0.5 - e.getX();
            dz = w[2] + 0.5 - e.getZ();
            dist = Math.hypot(dx, dz);
        }
        float yaw = (float) (Math.atan2(-dx, dz) * Mth.RAD_TO_DEG);
        e.setYRot(yaw);
        e.setYHeadRot(yaw);
        e.zza = last && dist < 0.8 ? (float) Math.max(0.3, dist) : 1f;
        boolean up = w[1] > Math.floor(e.getY() + 0.01) + 0.5;
        e.setJumping(e.onGround() && ((up && dist < 1.6) || (e.horizontalCollision && b.stall > 4)));
        if (dist < b.best - 0.05) {
            b.best = dist;
            b.stall = 0;
        } else if (++b.stall > 50) {
            b.stop("Du kommst nicht weiter, stehst bei " + PlayView.at(e.getBlockX(), (int) Math.floor(e.getY() + 0.01), e.getBlockZ()) + ".");
            e.setJumping(false);
            e.zza = 0;
            return;
        }
        if (++b.ticks > b.limit) {
            b.stop("Der Gang dauert zu lange, du stehst bei " + PlayView.at(e.getBlockX(), (int) Math.floor(e.getY() + 0.01), e.getBlockZ()) + ".");
            e.zza = 0;
            return;
        }
        if (e.tickCount % 5 == 0) e.serverLevel().getChunkSource().move(e);
    }

    private static String turn(ServerPlayer p, float yaw, float pitch) {
        p.setYRot(Mth.wrapDegrees(yaw));
        p.setYHeadRot(Mth.wrapDegrees(yaw));
        p.setXRot(Mth.clamp(pitch, -90, 90));
        return "Du schaust nach " + PlayView.facing(p.getYRot()) + ".";
    }

    private static String face(ServerPlayer p, Vec3 at) {
        Vec3 d = at.subtract(p.getEyePosition());
        float yaw = (float) (Math.atan2(-d.x, d.z) * Mth.RAD_TO_DEG);
        float pitch = (float) (-Math.atan2(d.y, Math.hypot(d.x, d.z)) * Mth.RAD_TO_DEG);
        return turn(p, yaw, pitch);
    }

    // ---- using things ----

    /** Where the eye hits the block when aiming at its middle, or why it cannot. */
    private static Object aim(ServerPlayer p, BlockPos pos) {
        ServerLevel level = p.serverLevel();
        if (!level.isLoaded(pos)) return "Das ist zu weit weg.";
        BlockState s = level.getBlockState(pos);
        VoxelShape shape = s.getShape(level, pos);
        Vec3 aim = shape.isEmpty() ? Vec3.atCenterOf(pos) : shape.bounds().getCenter().add(pos.getX(), pos.getY(), pos.getZ());
        Vec3 eye = p.getEyePosition();
        double len = eye.distanceTo(aim);
        if (len > REACH_BLOCK + 0.5) return "Zu weit weg (" + Math.round(len * 10) / 10.0 + " Blöcke, du reichst " + REACH_BLOCK + "). Geh näher heran.";
        Vec3 end = eye.add(aim.subtract(eye).scale((len + 0.5) / Math.max(0.01, len)));
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
        if (hit.getType() == HitResult.Type.BLOCK && !hit.getBlockPos().equals(pos)) {
            BlockPos o = hit.getBlockPos();
            return "Davor ist " + PlayView.name(level.getBlockState(o)) + " bei " + PlayView.at(o.getX(), o.getY(), o.getZ()) + ", du siehst es nicht.";
        }
        if (hit.getType() != HitResult.Type.BLOCK) {
            Direction face = Direction.getNearest(eye.x - aim.x, eye.y - aim.y, eye.z - aim.z);
            hit = new BlockHitResult(aim, face, pos, false);
        }
        if (eye.distanceTo(hit.getLocation()) > REACH_BLOCK) return "Zu weit weg (" + Math.round(eye.distanceTo(hit.getLocation()) * 10) / 10.0 + " Blöcke, du reichst " + REACH_BLOCK + ").";
        return hit;
    }

    private static String use(Bot b, ServerPlayer p, BlockPos pos) {
        Object a = aim(p, pos);
        if (a instanceof String why) return why;
        BlockHitResult hit = (BlockHitResult) a;
        face(p, hit.getLocation());
        ServerLevel level = p.serverLevel();
        BlockState before = level.getBlockState(pos);
        String was = PlayView.name(before);
        var menuBefore = p.containerMenu;
        p.connection.handleUseItemOn(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND, hit, ++b.sequence));
        BlockState after = level.getBlockState(pos);
        StringBuilder out = new StringBuilder("Benutzt: ").append(was).append(" bei ").append(PlayView.at(pos.getX(), pos.getY(), pos.getZ())).append('.');
        if (!after.equals(before)) {
            String now = describeState(after);
            out.append(" Jetzt: ").append(now.isEmpty() ? PlayView.name(after) : now).append('.');
        }
        if (p.containerMenu != menuBefore && p.containerMenu != p.inventoryMenu) {
            b.openAt = pos;
            if (p.containerMenu instanceof LecternMenu && level.getBlockEntity(pos) instanceof LecternBlockEntity l && l.hasBook()) {
                out.append("\nDas Buch \"").append(PlayView.name(l.getBook())).append("\":\n").append(PlayView.pages(l.getBook()));
            } else {
                out.append('\n').append(PlayView.container(p)).append("\n(take <platz> [anzahl], put <inventarplatz> [anzahl], close)");
            }
        } else if (after.equals(before)) {
            out.append(" Nichts sichtbar passiert.");
        }
        return out.toString();
    }

    /** The visible state of a block in words: open, on, down. */
    private static String describeState(BlockState s) {
        List<String> parts = new ArrayList<>();
        if (s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)) parts.add(s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN) ? "offen" : "zu");
        if (s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED)) parts.add(s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED) ? "an" : "aus");
        if (s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)) parts.add(s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT) ? "leuchtet" : "dunkel");
        return parts.isEmpty() ? "" : PlayView.name(s) + ", " + String.join(", ", parts);
    }

    private static String take(ServerPlayer p, int slot, int count) {
        List<Slot> slots = PlayView.containerSlots(p);
        if (slots.isEmpty()) return "Nichts ist offen. Öffne erst eine Truhe mit use.";
        if (slot > slots.size()) return "Diesen Platz gibt es nicht (1 bis " + slots.size() + ").";
        Slot s = slots.get(slot - 1);
        if (!s.hasItem()) return "Platz " + slot + " ist leer.";
        String what = PlayView.name(s.getItem());
        if (count < 0 || count >= s.getItem().getCount()) {
            // a shift click, as the game does it
            p.containerMenu.clicked(s.index, 0, ClickType.QUICK_MOVE, p);
        } else {
            ItemStack taken = s.safeTake(count, count, p);
            if (!p.getInventory().add(taken) && !taken.isEmpty()) s.safeInsert(taken);
        }
        p.containerMenu.broadcastChanges();
        return "Genommen: " + what + ".\n" + PlayView.container(p) + "\n" + PlayView.inventory(p);
    }

    private static String put(ServerPlayer p, int slot, int count) {
        List<Slot> theirs = PlayView.containerSlots(p);
        if (theirs.isEmpty()) return "Nichts ist offen. Öffne erst eine Truhe mit use.";
        Slot mine = null;
        for (Slot s : p.containerMenu.slots) if (s.container instanceof Inventory && s.getContainerSlot() == slot - 1) mine = s;
        if (mine == null || !mine.hasItem()) return "In deinem Inventar ist Platz " + slot + " leer.";
        String what = PlayView.name(mine.getItem());
        if (count < 0 || count >= mine.getItem().getCount()) {
            p.containerMenu.clicked(mine.index, 0, ClickType.QUICK_MOVE, p);
        } else {
            ItemStack moving = mine.getItem().split(count);
            mine.setChanged();
            for (Slot s : theirs) {
                if (moving.isEmpty()) break;
                if (s.mayPlace(moving)) moving = s.safeInsert(moving);
            }
            if (!moving.isEmpty()) p.getInventory().add(moving);
        }
        p.containerMenu.broadcastChanges();
        return "Hineingelegt: " + what + ".\n" + PlayView.container(p) + "\n" + PlayView.inventory(p);
    }

    private static String close(Bot b, ServerPlayer p) {
        if (p.containerMenu == p.inventoryMenu) return "Nichts ist offen.";
        p.connection.handleContainerClose(new ServerboundContainerClosePacket(p.containerMenu.containerId));
        b.openAt = null;
        return "Geschlossen.";
    }

    private static String frame(Bot b, ServerPlayer p, BlockPos pos, boolean punch) {
        ServerLevel level = p.serverLevel();
        Vec3 eye = p.getEyePosition();
        ItemFrame best = null;
        for (ItemFrame f : level.getEntitiesOfClass(ItemFrame.class, new AABB(pos).inflate(0.5))) {
            if (!f.getPos().equals(pos)) continue;
            if (best == null || eye.distanceToSqr(f.getBoundingBox().getCenter()) < eye.distanceToSqr(best.getBoundingBox().getCenter())) best = f;
        }
        if (best == null) return "Dort hängt kein Rahmen.";
        Vec3 c = best.getBoundingBox().getCenter();
        if (!PlayView.sees(p, PlayView.sight(level), c.x, c.y, c.z, pos.getX(), pos.getY(), pos.getZ())) return "Du siehst diesen Rahmen nicht.";
        if (eye.distanceTo(c) > REACH_ENTITY + 0.5) return "Zu weit weg (" + Math.round(eye.distanceTo(c) * 10) / 10.0 + " Blöcke, an Rahmen reichst du " + REACH_ENTITY + ").";
        face(p, c);
        if (punch) {
            p.connection.handleInteract(ServerboundInteractPacket.createAttackPacket(best, false));
        } else {
            // as a game does it: first at the spot looked at, then the entity itself
            p.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(best, false, InteractionHand.MAIN_HAND, c.subtract(best.position())));
            p.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(best, false, InteractionHand.MAIN_HAND));
        }
        ItemStack now = best.isRemoved() ? ItemStack.EMPTY : best.getItem();
        return (punch ? "Geschlagen. " : "Benutzt. ") + (best.isRemoved() ? "Der Rahmen ist weg." : now.isEmpty() ? "Der Rahmen ist leer." : "Im Rahmen: " + PlayView.name(now) + ", Drehung " + best.getRotation() + " von 8.")
                + "\n" + PlayView.inventory(p);
    }

    private static String hold(ServerPlayer p, int slot) {
        p.connection.handleSetCarriedItem(new ServerboundSetCarriedItemPacket(slot - 1));
        return PlayView.inventory(p);
    }

    private static String drop(ServerPlayer p, int count) {
        ItemStack hand = p.getInventory().getSelected();
        if (hand.isEmpty()) return "Deine Hand ist leer.";
        String what = PlayView.name(hand);
        if (count >= hand.getCount()) {
            p.connection.handlePlayerAction(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.DROP_ALL_ITEMS, BlockPos.ZERO, Direction.DOWN));
        } else {
            for (int k = 0; k < count; k++) p.connection.handlePlayerAction(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.DROP_ITEM, BlockPos.ZERO, Direction.DOWN));
        }
        return "Fallen gelassen aus " + what + ".\n" + PlayView.inventory(p);
    }

    private static String pickup(Bot b, ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        var sight = PlayView.sight(level);
        List<ItemEntity> items = new ArrayList<>();
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(2, 1, 2))) {
            Vec3 c = e.getBoundingBox().getCenter();
            if (PlayView.sees(p, sight, c.x, c.y, c.z, e.getBlockX(), (int) Math.floor(c.y), e.getBlockZ())) items.add(e);
        }
        if (items.isEmpty()) return "Hier liegt nichts in Reichweite (2 Blöcke).";
        items.sort(java.util.Comparator.comparingDouble(p::distanceToSqr));
        List<int[]> path = new ArrayList<>();
        int sy = (int) Math.floor(p.getY() + 0.01);
        for (ItemEntity e : items) {
            int[] w = {e.getBlockX(), Math.max(sy - 1, Math.min(sy + 1, e.getBlockY())), e.getBlockZ()};
            if (path.isEmpty() || path.get(path.size() - 1)[0] != w[0] || path.get(path.size() - 1)[2] != w[2]) path.add(w);
        }
        b.path = path;
        b.step = 0;
        b.stall = 0;
        b.ticks = 0;
        b.best = Double.MAX_VALUE;
        b.limit = path.size() * 30 + 40;
        return "Du gehst zu " + items.size() + " Sachen am Boden und hebst sie auf (was dir gehört, landet im Inventar).";
    }

    private static String command(ServerPlayer p, String line, String done) {
        p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack(), line);
        return done;
    }

    // ---- speaking ----

    /**
     * Speech as the voice chat carries it: in a station's box or a train only to the own group,
     * in the lobby (the open air) to everybody within 24 blocks who is in the open air too.
     * Only the played players can hear it; it lands in their inbox for the next look.
     */
    private static String say(Bot b, ServerPlayer p, String text) {
        Hunt hunt = EventMode.hunt();
        Runner me = hunt == null ? null : hunt.runner(p.getUUID().toString());
        String key = me == null ? null : EventMode.voiceKey(me);
        for (Bot o : bots.values()) {
            if (o == b || o.entity == null || o.entity.isRemoved()) continue;
            ServerPlayer q = o.entity;
            Runner r = hunt == null ? null : hunt.runner(q.getUUID().toString());
            String theirs = r == null || !r.online() ? null : EventMode.voiceKey(r);
            boolean hears;
            if (key != null) hears = key.equals(theirs);
            else hears = theirs == null && q.level() == p.level() && q.distanceTo(p) <= 24;
            if (hears) o.note("Stimme", b.name + " sagt: \"" + text + "\"");
        }
        return "Gesagt: \"" + text + "\"";
    }
}
