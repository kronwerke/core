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
import net.minecraft.network.protocol.game.ClientboundSoundEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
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
        /** The walk goes straight to its one point, without a way planned (go). */
        boolean straight;
        /** Opens the doors in its way by itself (the server's own test run). */
        boolean hands;
        int opened;
        /** The container opened with use, while it is open. */
        BlockPos openAt;
        /** A right click held on a block (a crank turned): where, the hit, and how many ticks still. */
        BlockPos holdAt;
        BlockHitResult holdHit;
        int holdTicks;

        Bot(UUID id, String name) {
            this.id = id;
            this.name = name;
        }

        void note(String kind, String text) {
            if (text == null || text.isBlank()) return;
            long now = System.currentTimeMillis();
            synchronized (inbox) {
                // the same line again within a few seconds (a bar over the hotbar sent each second) is one line
                Msg last = inbox.peekLast();
                if (last != null && last.kind.equals(kind) && last.text.equals(text) && now - last.at < 5000) return;
                inbox.add(new Msg(now, kind, text));
                while (inbox.size() > 80) {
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
    private static final int LOOK = 1200, LOOK_ALL = 4000, NEAR = 6, FAR = 32;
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
                        .then(Commands.literal("leave").executes(EventPlay::leave))
                        .then(Commands.literal("look").executes(c -> look(c, ""))
                                .then(Commands.literal("map").executes(c -> look(c, "map")))
                                .then(Commands.literal("all").executes(c -> look(c, "all")))
                                .then(Commands.literal("front").executes(c -> look(c, "front")))
                                .then(Commands.literal("at").then(xyz(c -> act(c, (b, p) -> lookAt(p, new BlockPos(i(c, "x"), i(c, "y"), i(c, "z"))), false)))))
                        .then(Commands.literal("book").executes(c -> act(c, (b, p) -> PlayView.book(EventMode.view(p)), false)))
                        .then(Commands.literal("walk")
                                // walk x z, or walk x y z
                                .then(Commands.argument("x", DoubleArgumentType.doubleArg()).then(Commands.argument("b", DoubleArgumentType.doubleArg())
                                        .executes(c -> act(c, (b, p) -> walk(b, p, d(c, "x"), Double.NaN, d(c, "b")), true))
                                        .then(Commands.argument("c", DoubleArgumentType.doubleArg())
                                                .executes(c -> act(c, (b, p) -> walk(b, p, d(c, "x"), d(c, "b"), d(c, "c")), true))))))
                        .then(Commands.literal("go").then(Commands.argument("dir", StringArgumentType.word())
                                .executes(c -> act(c, (b, p) -> go(b, p, StringArgumentType.getString(c, "dir"), 1), true))
                                .then(Commands.argument("blocks", IntegerArgumentType.integer(1, 16))
                                        .executes(c -> act(c, (b, p) -> go(b, p, StringArgumentType.getString(c, "dir"), i(c, "blocks")), true)))))
                        .then(Commands.literal("turn").then(Commands.argument("yaw", FloatArgumentType.floatArg())
                                .executes(c -> act(c, (b, p) -> turn(p, FloatArgumentType.getFloat(c, "yaw"), p.getXRot()), true))
                                .then(Commands.argument("pitch", FloatArgumentType.floatArg(-90, 90))
                                        .executes(c -> act(c, (b, p) -> turn(p, FloatArgumentType.getFloat(c, "yaw"), FloatArgumentType.getFloat(c, "pitch")), true)))))
                        .then(Commands.literal("face").then(xyz(c -> act(c, (b, p) -> face(p, new Vec3(i(c, "x") + 0.5, i(c, "y") + 0.5, i(c, "z") + 0.5)), true))))
                        .then(Commands.literal("use").executes(c -> act(c, EventPlay::useItem, true))
                                .then(xyz(c -> act(c, (b, p) -> use(b, p, new BlockPos(i(c, "x"), i(c, "y"), i(c, "z"))), true)))
                                .then(Commands.literal("sneak").then(xyz(c -> act(c, (b, p) -> use(b, p, new BlockPos(i(c, "x"), i(c, "y"), i(c, "z")), true), true))))
                                .then(Commands.literal("hold").then(Commands.argument("seconds", IntegerArgumentType.integer(1, 30))
                                        .then(xyz(c -> act(c, (b, p) -> hold(b, p, new BlockPos(i(c, "x"), i(c, "y"), i(c, "z")), i(c, "seconds")), true))))))
                        .then(Commands.literal("throw").then(xyz(c -> act(c, (b, p) -> throwAt(b, p, new BlockPos(i(c, "x"), i(c, "y"), i(c, "z"))), true))))
                        .then(Commands.literal("take").then(Commands.argument("slot", IntegerArgumentType.integer(1, 200))
                                .executes(c -> act(c, (b, p) -> take(p, i(c, "slot"), -1), true))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 64)).executes(c -> act(c, (b, p) -> take(p, i(c, "slot"), i(c, "count")), true)))))
                        .then(Commands.literal("put").then(Commands.argument("slot", IntegerArgumentType.integer(1, 36))
                                .executes(c -> act(c, (b, p) -> put(p, i(c, "slot"), -1), true))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 64)).executes(c -> act(c, (b, p) -> put(p, i(c, "slot"), i(c, "count")), true))
                                        .then(Commands.argument("into", IntegerArgumentType.integer(1, 200))
                                                .executes(c -> act(c, (b, p) -> put(p, i(c, "slot"), i(c, "count"), i(c, "into")), true))))))
                        .then(Commands.literal("close").executes(c -> act(c, (b, p) -> close(b, p), true)))
                        .then(Commands.literal("frame").then(xyz(c -> act(c, (b, p) -> frame(b, p, new BlockPos(i(c, "x"), i(c, "y"), i(c, "z")), false), true))))
                        .then(Commands.literal("frame-take").then(xyz(c -> act(c, (b, p) -> frame(b, p, new BlockPos(i(c, "x"), i(c, "y"), i(c, "z")), true), true))))
                        .then(Commands.literal("hold").then(Commands.argument("slot", IntegerArgumentType.integer(1, 9)).executes(c -> act(c, (b, p) -> hold(p, i(c, "slot")), true))))
                        .then(Commands.literal("drop").executes(c -> act(c, (b, p) -> drop(p, 1), true))
                                .then(Commands.argument("count", IntegerArgumentType.integer(1, 64)).executes(c -> act(c, (b, p) -> drop(p, i(c, "count")), true))))
                        .then(Commands.literal("pickup").executes(c -> act(c, EventPlay::pickup, true)))
                        .then(Commands.literal("stand").executes(c -> act(c, (b, p) -> {
                            b.path = null;
                            // sitting (a bench, a chair): up, as sneaking does
                            if (p.isPassenger()) {
                                p.stopRiding();
                                return "Du stehst auf.";
                            }
                            return "Du stehst still.";
                        }, true)))
                        .then(Commands.literal("jump").executes(c -> act(c, (b, p) -> {
                            b.jump = 3;
                            return "Du springst.";
                        }, true)))
                        .then(Commands.literal("answer").then(Commands.argument("text", StringArgumentType.greedyString())
                                .executes(c -> act(c, (b, p) -> command(p, "jagd antwort " + StringArgumentType.getString(c, "text"), "Antwort gegeben."), true))))
                        .then(Commands.literal("done").executes(c -> act(c, (b, p) -> command(p, "jagd fertig", "Fertig gemeldet."), true)))
                        .then(Commands.literal("skip").executes(c -> act(c, (b, p) -> command(p, "jagd weiter", "Weiterfahren gewünscht."), true)))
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
        EventMode.active(b.entity);
        String result;
        try {
            result = a.run(b, b.entity);
        } catch (RuntimeException e) {
            de.kronwerke.core.KronwerkeCore.LOGGER.warn("play: {} failed: {}", b.name, e.toString());
            result = "Das ging nicht (" + e.getClass().getSimpleName() + ").";
        }
        StringBuilder out = new StringBuilder(result);
        if (brief) out.append('\n').append(brief(b, b.entity));
        String news = news(b, 12);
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
            b.append(": ").append(PlayView.place(p, EventMode.view(p))).append(", ").append(PlayView.at(p.getBlockX(), p.getBlockY(), p.getBlockZ()));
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
        if (EventTrains.level(server, lobby.dim()) == null) return fail(c, "Die Welt der Lobby (" + lobby.dim() + ") gibt es nicht.");
        Bot b = add(server, name);
        if (b == null) return fail(c, name + " konnte nicht beitreten (siehe Log).");
        return reply(c, name + " ist im Spiel.\n" + brief(b, b.entity) + "\n" + news(b, 6));
    }

    /** A played player comes into the lobby; null when that failed. */
    static Bot add(MinecraftServer server, String name) {
        EventData.Pos lobby = EventMode.hunt().rules().lobby();
        ServerLevel level = lobby == null ? null : EventTrains.level(server, lobby.dim());
        if (level == null) return null;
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
            return null;
        } finally {
            joining.remove(id);
        }
        return b;
    }

    private static int leave(CommandContext<CommandSourceStack> c) {
        Bot b = bot(c);
        if (b == null) return 0;
        remove(c.getSource().getServer(), b);
        return reply(c, b.name + " hat das Spiel verlassen.");
    }

    static void remove(MinecraftServer server, Bot b) {
        bots.remove(b.id);
        if (b.entity != null) LoadTest.remove(server, b.entity);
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
            } else if (packet instanceof ClientboundSoundPacket sp) {
                sound(b, sp.getSound().value().getLocation().getPath(), sp.getSource(), sp.getX(), sp.getY(), sp.getZ(), sp.getPitch());
            } else if (packet instanceof ClientboundSoundEntityPacket se) {
                LoadBot e = b.entity;
                net.minecraft.world.entity.Entity src = e == null ? null : e.level().getEntity(se.getId());
                if (src != null) sound(b, se.getSound().value().getLocation().getPath(), se.getSource(), src.getX(), src.getY(), src.getZ(), se.getPitch());
            } else if (packet instanceof ClientboundPlayerPositionPacket pp) {
                b.teleport = pp.getId();
                // the server puts the player somewhere else (a train, a station): the screen shows it at once
                LoadBot e = b.entity;
                if (e != null && b.last != null && (e.level() != b.lastLevel || e.position().distanceToSqr(b.last) > 64)) {
                    b.note("Ort", "Du bist jetzt woanders, bei " + PlayView.at(e.getBlockX(), (int) Math.floor(e.getY() + 0.01), e.getBlockZ()) + ".");
                }
            }
        } catch (RuntimeException e) {
            de.kronwerke.core.KronwerkeCore.LOGGER.debug("play: a packet for {} did not read: {}", b.name, e.toString());
        }
    }

    private static final String[] NOTES = {"Fis", "G", "Gis", "A", "B", "H", "C", "Cis", "D", "Dis", "E", "F"};

    /**
     * A sound as a player hears it, with the subtitles on: what, from where, and for a note its
     * pitch. Footsteps, the weather, the wind and the train's own rattle are left out.
     */
    private static void sound(Bot b, String path, net.minecraft.sounds.SoundSource source, double x, double y, double z, float pitch) {
        switch (source) {
            case AMBIENT, WEATHER, MUSIC, HOSTILE -> {
                return;
            }
            default -> {
            }
        }
        if (path.contains(".step") || path.contains(".fall") || path.contains("minecart") || path.contains("ambient") || path.contains(".swim") || path.contains("item.pickup")
                || path.contains(".hurt") || path.contains("attack")) return;
        LoadBot e = b.entity;
        if (e == null) return;
        double d = Math.sqrt(e.distanceToSqr(x, y, z));
        if (d > 32) return;
        String what = path.replace('_', ' ').replace('.', ' ');
        if (path.startsWith("block.note_block.")) {
            int n = Math.round((float) (12 * Math.log(pitch) / Math.log(2))) + 12;
            what = "Ton (" + path.substring("block.note_block.".length()).replace('_', ' ') + "), Höhe " + (n >= 0 && n <= 24 ? NOTES[n % 12] + (n >= 12 ? " hoch" : "") : String.valueOf(pitch));
        }
        b.note("Geräusch", what + ", " + (d < 2 ? "direkt bei dir" : Math.round(d) + " Blöcke entfernt, bei " + PlayView.at(Mth.floor(x), Mth.floor(y), Mth.floor(z))));
    }

    /**
     * The lines since the last call, oldest first, each with how long ago; taken out of the
     * inbox. More than max stay in it for the next call, so no line is lost to a short answer.
     */
    private static String news(Bot b, int max) {
        List<Msg> all = new ArrayList<>();
        int dropped, left;
        synchronized (b.inbox) {
            while (all.size() < max && !b.inbox.isEmpty()) all.add(b.inbox.poll());
            left = b.inbox.size();
            dropped = b.dropped;
            b.dropped = 0;
        }
        if (all.isEmpty() && dropped == 0) return "";
        long now = System.currentTimeMillis();
        StringBuilder out = new StringBuilder("Neu:");
        if (dropped > 0) out.append(" (").append(dropped).append(" ältere Zeilen sind verloren, zu lange nicht nachgesehen)");
        for (Msg m : all) {
            String text = m.text.replace('\n', ' ').strip();
            if (text.length() > 1500) text = text.substring(0, 1497) + "...";
            out.append("\n  vor ").append(Math.max(0, (now - m.at) / 1000)).append(" s, ").append(m.kind).append(": ").append(text);
        }
        if (left > 0) out.append("\n  (").append(left).append(" weitere Zeilen beim nächsten Aufruf)");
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
        if (!hud.isEmpty()) s.append(" | ").append(PlayView.join(hud.subList(0, Math.min(hud.size(), 4))));
        return s.toString();
    }

    private static int look(CommandContext<CommandSourceStack> c, String mode) {
        Bot b = bot(c);
        if (b == null) return 0;
        ServerPlayer p = b.entity;
        EventMode.active(p);
        JsonObject v = EventMode.view(p);
        StringBuilder out = new StringBuilder();
        out.append("Du: ").append(PlayView.place(p, v)).append(", ").append(PlayView.at(p.getBlockX(), (int) Math.floor(p.getY() + 0.01), p.getBlockZ()))
                .append(", Blick ").append(PlayView.facing(p.getYRot())).append(" (").append(Math.round(Mth.wrapDegrees(p.getYRot()))).append(')');
        String car = PlayView.car(p);
        if (!car.isEmpty()) out.append(", ").append(car);
        if (b.path != null) out.append(", gehst noch etwa ").append(seconds(b, p)).append(" s");
        List<String> hud = PlayView.hud(v);
        if (!hud.isEmpty()) out.append("\nEcke: ").append(PlayView.join(hud));
        Component bar = EventMode.barName(p);
        if (bar != null) out.append("\nLeiste oben: ").append(PlayView.de(bar));
        String open = PlayView.container(p);
        if (!open.isEmpty()) out.append('\n').append(open);
        String news = news(b, mode.equals("all") ? 30 : 15);
        if (!news.isEmpty()) out.append('\n').append(news);
        if (mode.equals("map")) out.append('\n').append(PlayView.map(p, 12));
        if (mode.equals("front")) out.append('\n').append(PlayView.front(p, 12, FAR));
        boolean picture = mode.equals("map") || mode.equals("front");
        int budget = mode.equals("all") || picture ? LOOK_ALL : LOOK;
        String inv = PlayView.inventory(p);
        // the things in sight: all of them, or the near ones and those that changed since the last look
        List<PlayView.Thing> things = PlayView.things(p, FAR, b.openAt);
        Map<String, String> before = new HashMap<>(b.seen);
        boolean first = before.isEmpty();
        b.seen.clear();
        for (PlayView.Thing t : things) b.seen.put(t.key(), t.what());
        // what changed first, then the near ones, then what came into sight since the last look
        List<String> shown = new ArrayList<>();
        int more = 0;
        // many lines since the last look still leave room for the nearest things
        int room = Math.max(300, budget - out.length() - inv.length() - 40);
        for (int pass = 0; pass < 3; pass++) {
            for (PlayView.Thing t : things) {
                String was = before.get(t.key());
                boolean changed = was != null && !was.equals(t.what()), fresh = was == null && !first;
                int kind = changed ? 0 : mode.equals("all") || t.dist() <= NEAR + 1 ? 1 : fresh ? 2 : -1;
                if (kind != pass) {
                    if (kind < 0 && pass == 0) more++;
                    continue;
                }
                String line = (changed ? "jetzt " : fresh ? "neu: " : "") + t.line();
                if (room - line.length() - 3 < 0) {
                    more++;
                    continue;
                }
                room -= line.length() + 3;
                shown.add(line);
            }
        }
        if (!picture) {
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
            // a block up a ladder takes about as long as two on the level
            len += Math.hypot(w[0] + 0.5 - at.x, w[2] + 0.5 - at.z) + Math.abs(w[1] - at.y) * 2;
            at = new Vec3(w[0] + 0.5, w[1], w[2] + 0.5);
        }
        return Math.max(1, Math.round(len / 4.3));
    }

    static String walk(Bot b, ServerPlayer p, double x, double y, double z) {
        // whoever sits gets up first, as a player sneaks off a seat
        if (p.isPassenger()) p.stopRiding();
        boolean hasY = !Double.isNaN(y);
        int sx = p.getBlockX(), sy = (int) Math.floor(p.getY() + 0.01), sz = p.getBlockZ();
        int tx = Mth.floor(x), tz = Mth.floor(z), ty = hasY ? Mth.floor(y) : sy;
        if (Math.abs(tx - sx) > 48 || Math.abs(tz - sz) > 48) return "Zu weit für einen Gang (höchstens 48 Blöcke). Geh in Etappen.";
        List<int[]> path = Walk.path(PlayView.ground(p.serverLevel(), b.hands), sx, sy, sz, tx, ty, tz, hasY, 48, 40_000);
        if (path == null) return "Kein Weg dorthin.";
        if (path.isEmpty()) return "Du bist schon da.";
        follow(b, path);
        int[] end = path.get(path.size() - 1);
        return "Läuft, etwa " + seconds(b, p) + " Sekunden, bis " + PlayView.at(end[0], end[1], end[2]) + ".";
    }

    /** Walks this way, block by block. */
    static void follow(Bot b, List<int[]> path) {
        b.path = path;
        b.straight = false;
        b.step = 0;
        b.stall = 0;
        b.ticks = 0;
        b.best = Double.MAX_VALUE;
        b.limit = path.size() * 20 + 100;
        b.opened = -99;
    }

    /**
     * Every server tick, whether or not the players' chunks tick yet: the teleports confirmed as
     * a game confirms them, and the chunks round each player asked for as a game's moves ask for
     * them. A player's own tick runs only where its chunk already ticks, so after a jump far
     * away (a train, a station) nothing else would load the ground under it.
     */
    static void serverTick(MinecraftServer server) {
        if (bots.isEmpty()) return;
        int now = server.getTickCount();
        for (Bot b : bots.values()) {
            LoadBot e = b.entity;
            if (e == null || e.isRemoved()) continue;
            int tp = b.teleport;
            if (tp >= 0) {
                b.teleport = -1;
                e.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(tp));
            }
            if (now % 10 == 0) e.serverLevel().getChunkSource().move(e);
        }
    }

    /** Every tick of the player, before its own: the next step of a walk. */
    private static void tick(LoadBot e) {
        Bot b = bots.get(e.getUUID());
        if (b == null) return;
        Vec3 pos = e.position();
        boolean moved = b.last != null && (e.level() != b.lastLevel || pos.distanceToSqr(b.last) > 9);
        b.last = pos;
        b.lastLevel = e.level();
        if (moved && b.path != null) b.stop("Du wurdest woanders hingebracht, der Gang ist abgebrochen.");
        if (b.openAt != null && e.containerMenu == e.inventoryMenu) b.openAt = null;
        if (b.holdTicks > 0) {
            // a held mouse button: the game sends the click again every four ticks while it is down
            b.holdTicks--;
            if (b.holdTicks % 4 == 0 && b.holdHit != null && e.connection != null) {
                try {
                    e.connection.handleUseItemOn(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND, b.holdHit, ++b.sequence));
                } catch (RuntimeException ex) {
                    b.holdTicks = 0;
                }
            }
            if (b.holdTicks == 0 && b.holdAt != null) {
                b.note("Hand", "Losgelassen bei " + PlayView.at(b.holdAt.getX(), b.holdAt.getY(), b.holdAt.getZ()) + ". Jetzt: " + PlayView.looks(e.serverLevel(), b.holdAt, e) + ".");
                b.holdAt = null;
                b.holdHit = null;
            }
        }
        spring(e);
        e.xxa = 0;
        e.zza = 0;
        // in water a player holds the jump key to keep the head above it
        boolean swim = e.isInWater();
        if (b.path == null) {
            e.setJumping(b.jump > 0 || swim);
            if (b.jump > 0) b.jump--;
            return;
        }
        int[] w = b.path.get(b.step);
        boolean last = b.step == b.path.size() - 1;
        double dx = w[0] + 0.5 - e.getX(), dz = w[2] + 0.5 - e.getZ(), dist = Math.hypot(dx, dz);
        boolean level = b.straight || Math.abs(e.getY() - w[1]) < 0.9;
        if (dist < (last ? 0.25 : 0.45) && level) {
            b.step++;
            b.stall = 0;
            b.best = Double.MAX_VALUE;
            if (b.step >= b.path.size()) {
                b.stop("Angekommen bei " + PlayView.at(e.getBlockX(), (int) Math.floor(e.getY() + 0.01), e.getBlockZ()) + ".");
                e.setJumping(swim);
                return;
            }
            w = b.path.get(b.step);
            last = b.step == b.path.size() - 1;
            dx = w[0] + 0.5 - e.getX();
            dz = w[2] + 0.5 - e.getZ();
            dist = Math.hypot(dx, dz);
        }
        int feet = (int) Math.floor(e.getY() + 0.01);
        if (b.hands && b.ticks - b.opened > 12) {
            for (int k = Math.max(0, b.step - 1); k < Math.min(b.step + 2, b.path.size()); k++) {
                int[] q = b.path.get(k);
                BlockPos door = new BlockPos(q[0], q[1], q[2]);
                if (Math.hypot(q[0] + 0.5 - e.getX(), q[2] + 0.5 - e.getZ()) > 2.2 || !PlayView.opens(e.serverLevel().getBlockState(door))) continue;
                b.opened = b.ticks;
                use(b, e, door);
                break;
            }
        }
        boolean up = !b.straight && w[1] > feet, down = !b.straight && w[1] < feet;
        float yaw = (float) (Math.atan2(-dx, dz) * Mth.RAD_TO_DEG);
        if (e.onClimbable() && dist < 0.6 && (up || down)) {
            // on a ladder: up by walking into the wall it hangs on, down by letting go of the keys
            BlockState s = e.serverLevel().getBlockState(e.blockPosition());
            if (s.hasProperty(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING)) yaw = s.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING).getOpposite().toYRot();
            e.zza = up ? 1f : 0f;
            e.setJumping(false);
        } else {
            e.zza = last && dist < 0.8 ? (float) Math.max(0.3, dist) : 1f;
            e.setJumping(swim || (e.onGround() && ((up && dist < 1.6) || (e.horizontalCollision && b.stall > 4 && !(b.straight && b.hands)))));
        }
        e.setYRot(yaw);
        e.setYHeadRot(yaw);
        double gap = b.straight ? dist : Math.sqrt(dist * dist + (w[1] - e.getY()) * (w[1] - e.getY()));
        if (gap < b.best - 0.05) {
            b.best = gap;
            b.stall = 0;
        } else if (++b.stall > 50) {
            b.stop("Du kommst nicht weiter, stehst bei " + PlayView.at(e.getBlockX(), feet, e.getBlockZ()) + ".");
            e.setJumping(false);
            e.zza = 0;
            return;
        }
        if (++b.ticks > b.limit) {
            b.stop("Der Gang dauert zu lange, du stehst bei " + PlayView.at(e.getBlockX(), feet, e.getBlockZ()) + ".");
            e.zza = 0;
            return;
        }
        if (e.tickCount % 5 == 0) e.serverLevel().getChunkSource().move(e);
    }

    /**
     * A slime block pushed up by a piston throws whoever stands on it. The server leaves that to
     * a player's own game (PistonMovingBlockEntity skips players), so without one it is done here.
     */
    private static void spring(LoadBot e) {
        for (int d = 0; d <= 1; d++) {
            BlockPos under = e.blockPosition().below(d);
            if (e.serverLevel().getBlockEntity(under) instanceof net.minecraft.world.level.block.piston.PistonMovingBlockEntity m && m.isExtending()
                    && m.getMovementDirection() == Direction.UP && m.getMovedState().is(net.minecraft.world.level.block.Blocks.SLIME_BLOCK)) {
                Vec3 v = e.getDeltaMovement();
                e.setDeltaMovement(v.x, 1, v.z);
                e.setOnGround(false);
                return;
            }
        }
    }

    /** The ways one can look or step, as the compass names them: north, north east, ... */
    private static final Map<String, int[]> DIRECTIONS = new LinkedHashMap<>();

    static {
        String[][] names = {{"n", "norden", "north"}, {"no", "nordosten", "ne", "northeast"}, {"o", "osten", "e", "east"}, {"so", "südosten", "suedosten", "se", "southeast"},
                {"s", "süden", "sueden", "south"}, {"sw", "südwesten", "suedwesten", "southwest"}, {"w", "westen", "west"}, {"nw", "nordwesten", "northwest"}};
        int[][] steps = {{0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}};
        for (int i = 0; i < names.length; i++) for (String n : names[i]) DIRECTIONS.put(n, steps[i]);
    }

    /**
     * Straight ahead without a plan, as a player holds the key: so many blocks that way, over
     * whatever holds (also what nobody sees), into the water or down where nothing does.
     */
    private static String go(Bot b, ServerPlayer p, String dir, int blocks) {
        if (p.isPassenger()) p.stopRiding();
        int[] d = DIRECTIONS.get(dir.toLowerCase(java.util.Locale.ROOT));
        if (d == null) return "Welche Richtung? n, no, o, so, s, sw, w oder nw.";
        int tx = p.getBlockX() + d[0] * blocks, tz = p.getBlockZ() + d[1] * blocks;
        straight(b, p, tx, tz);
        return "Du gehst " + blocks + (blocks == 1 ? " Block" : " Blöcke") + " nach " + PlayView.facing((float) (Math.atan2(-d[0], d[1]) * Mth.RAD_TO_DEG)) + ", bis " + tx + " " + tz + ".";
    }

    /** Straight to that column, whatever lies between. */
    static void straight(Bot b, ServerPlayer p, int tx, int tz) {
        follow(b, new ArrayList<>(List.<int[]>of(new int[] {tx, (int) Math.floor(p.getY() + 0.01), tz})));
        b.straight = true;
        b.limit = (int) Math.hypot(tx - p.getX(), tz - p.getZ()) * 12 + 40;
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

    /**
     * Where the eye hits the block when aiming at it, or why it cannot: the middle of its shape
     * first, then points near its corners, as a player aims past a pane at the part they see.
     * The aim stops at what the game's own aim stops at (glass too: one clicks the glass).
     */
    private static Object aim(ServerPlayer p, BlockPos pos) {
        return aim(p, p.getEyePosition(), pos);
    }

    static Object aim(ServerPlayer p, Vec3 eye, BlockPos pos) {
        ServerLevel level = p.serverLevel();
        if (!level.isLoaded(pos)) return "Das ist zu weit weg.";
        VoxelShape shape = level.getBlockState(pos).getShape(level, pos);
        AABB box = shape.isEmpty() ? new AABB(0, 0, 0, 1, 1, 1) : shape.bounds();
        Vec3 c = box.getCenter();
        BlockHitResult first = null;
        String far = null;
        for (int k = -1; k < 8; k++) {
            double x = k < 0 ? c.x : (k & 1) == 0 ? box.minX * 0.8 + c.x * 0.2 : box.maxX * 0.8 + c.x * 0.2;
            double y = k < 0 ? c.y : (k & 2) == 0 ? box.minY * 0.8 + c.y * 0.2 : box.maxY * 0.8 + c.y * 0.2;
            double z = k < 0 ? c.z : (k & 4) == 0 ? box.minZ * 0.8 + c.z * 0.2 : box.maxZ * 0.8 + c.z * 0.2;
            Vec3 aim = new Vec3(pos.getX() + x, pos.getY() + y, pos.getZ() + z);
            double len = eye.distanceTo(aim);
            if (len > REACH_BLOCK + 0.5) {
                if (far == null) far = "Zu weit weg (" + Math.round(len * 10) / 10.0 + " Blöcke, du reichst " + REACH_BLOCK + "). Geh näher heran.";
                continue;
            }
            Vec3 end = eye.add(aim.subtract(eye).scale((len + 0.5) / Math.max(0.01, len)));
            BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, p));
            if (hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos)) {
                if (eye.distanceTo(hit.getLocation()) <= REACH_BLOCK) return hit;
                if (far == null) far = "Zu weit weg (" + Math.round(eye.distanceTo(hit.getLocation()) * 10) / 10.0 + " Blöcke, du reichst " + REACH_BLOCK + ").";
                continue;
            }
            if (hit.getType() != HitResult.Type.BLOCK && shape.isEmpty()) {
                // a block without an outline (air, a plant without one): clicked where aimed
                return new BlockHitResult(aim, Direction.getNearest(eye.x - aim.x, eye.y - aim.y, eye.z - aim.z), pos, false);
            }
            if (first == null && hit.getType() == HitResult.Type.BLOCK) first = hit;
        }
        if (first != null) {
            BlockPos o = first.getBlockPos();
            return "Davor ist " + PlayView.name(level.getBlockState(o)) + " bei " + PlayView.at(o.getX(), o.getY(), o.getZ()) + ", du kommst nicht heran.";
        }
        return far != null ? far : "Das triffst du von hier nicht.";
    }

    static String use(Bot b, ServerPlayer p, BlockPos pos) {
        return use(b, p, pos, false);
    }

    /** One block looked at closely, as a player looks at it (within 12 blocks, in sight): what it is and how it looks. */
    private static String lookAt(ServerPlayer p, BlockPos pos) {
        Vec3 eye = p.getEyePosition(), c = Vec3.atCenterOf(pos);
        if (eye.distanceTo(c) > 12) return "Zu weit weg, um es genau zu sehen (höchstens 12 Blöcke).";
        var hit = p.level().clip(new ClipContext(eye, c, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && !hit.getBlockPos().equals(pos)
                && hit.getLocation().distanceTo(c) > 0.9) return "Davor ist " + PlayView.name(p.level().getBlockState(hit.getBlockPos())) + ", du siehst es nicht.";
        StringBuilder out = new StringBuilder("Bei " + PlayView.at(pos.getX(), pos.getY(), pos.getZ()) + ": " + PlayView.looks(p.serverLevel(), pos, p) + ".");
        for (ItemFrame f : p.level().getEntitiesOfClass(ItemFrame.class, new net.minecraft.world.phys.AABB(pos).inflate(0.6)))
            out.append(" Rahmen mit ").append(f.getItem().isEmpty() ? "nichts" : PlayView.name(f.getItem())).append('.');
        return out.toString();
    }

    /** The right mouse button held down on a block for some seconds (a crank turned); what it did is told when it is let go. */
    static String hold(Bot b, ServerPlayer p, BlockPos pos, int seconds) {
        Object a = aim(p, pos);
        if (a instanceof String why) return why;
        BlockHitResult hit = (BlockHitResult) a;
        face(p, hit.getLocation());
        b.holdAt = pos;
        b.holdHit = hit;
        b.holdTicks = seconds * 20;
        p.connection.handleUseItemOn(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND, hit, ++b.sequence));
        return "Du hältst die rechte Maustaste auf " + PlayView.name(p.serverLevel().getBlockState(pos)) + " bei " + PlayView.at(pos.getX(), pos.getY(), pos.getZ()) + " gedrückt, "
                + seconds + " Sekunden. Bleib dabei stehen; beim nächsten look siehst du, was passiert ist.";
    }

    /** A right click on a block, sneaking if asked (a player's shift click: turning a dial back). */
    private static String use(Bot b, ServerPlayer p, BlockPos pos, boolean sneak) {
        Object a = aim(p, pos);
        if (a instanceof String why) return why;
        BlockHitResult hit = (BlockHitResult) a;
        face(p, hit.getLocation());
        ServerLevel level = p.serverLevel();
        BlockState before = level.getBlockState(pos);
        String was = PlayView.name(before);
        var menuBefore = p.containerMenu;
        String looked = PlayView.looks(level, pos, p);
        if (sneak) p.setShiftKeyDown(true);
        try {
            p.connection.handleUseItemOn(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND, hit, ++b.sequence));
        } finally {
            if (sneak) p.setShiftKeyDown(false);
        }
        BlockState after = level.getBlockState(pos);
        String looksNow = PlayView.looks(level, pos, p);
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
        } else if (after.equals(before) && !looksNow.equals(looked)) {
            out.append(" Jetzt: ").append(looksNow).append('.');
        } else if (after.equals(before)) {
            out.append(" Nichts sichtbar passiert.");
        }
        return out.toString();
    }

    /** A right click into the air with what is in the hand (eat, throw, read), the way the player looks. */
    private static String useItem(Bot b, ServerPlayer p) {
        ItemStack hand = p.getInventory().getSelected();
        if (hand.isEmpty()) return "Deine Hand ist leer.";
        String what = PlayView.name(hand);
        p.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, ++b.sequence, p.getYRot(), p.getXRot()));
        return "Benutzt: " + what + ", Blick " + PlayView.facing(p.getYRot()) + ".";
    }

    /** How fast a thrown snowball or egg leaves the hand, in blocks a tick; its gravity and drag. */
    private static final double THROW_SPEED = 1.5, THROW_GRAVITY = 0.03, THROW_DRAG = 0.99;

    /**
     * Throws what is in the hand at the block: the player aims as one learns to, a little
     * higher the farther the target, so the arc ends there (the game adds its own small
     * scatter). Only at a block in sight.
     */
    static String throwAt(Bot b, ServerPlayer p, BlockPos pos) {
        ItemStack hand = p.getInventory().getSelected();
        if (hand.isEmpty()) return "Deine Hand ist leer.";
        ServerLevel level = p.serverLevel();
        if (!level.isLoaded(pos)) return "Das ist zu weit weg.";
        Vec3 aim = PlayView.seenPoint(p, PlayView.sight(level), level, pos);
        if (aim == null) return "Du siehst " + PlayView.at(pos.getX(), pos.getY(), pos.getZ()) + " nicht.";
        Vec3 from = p.getEyePosition().subtract(0, 0.1, 0);
        double dist = Math.hypot(aim.x - from.x, aim.z - from.z), rise = aim.y - from.y;
        if (dist > 40) return "Zu weit zum Werfen (" + Math.round(dist) + " Blöcke).";
        Float pitch = null;
        double best = 0.6;
        for (float a = -60; a <= 60; a += 0.25f) {
            double miss = Math.abs(arc(a, dist) - rise);
            if (miss < best) {
                best = miss;
                pitch = a;
            }
        }
        if (pitch == null) return "So weit wirfst du nicht.";
        float yaw = (float) (Math.atan2(-(aim.x - from.x), aim.z - from.z) * Mth.RAD_TO_DEG);
        turn(p, yaw, pitch);
        String what = PlayView.name(hand.copyWithCount(1));
        p.connection.handleUseItem(new ServerboundUseItemPacket(InteractionHand.MAIN_HAND, ++b.sequence, p.getYRot(), p.getXRot()));
        return "Geworfen: " + what + " auf " + PlayView.at(pos.getX(), pos.getY(), pos.getZ()) + ". Was es trifft, siehst du gleich.";
    }

    /** How high over the hand a throw at this pitch (degrees, negative up) is when it has come so far. */
    private static double arc(float pitch, double dist) {
        double r = Math.toRadians(pitch), vh = Math.cos(r) * THROW_SPEED, vy = -Math.sin(r) * THROW_SPEED, h = 0, y = 0;
        for (int t = 0; t < 200; t++) {
            if (h + vh >= dist) return y + vy * (dist - h) / vh;
            h += vh;
            y += vy;
            vh *= THROW_DRAG;
            vy = vy * THROW_DRAG - THROW_GRAVITY;
            if (vh < 1e-3) break;
        }
        return Double.NEGATIVE_INFINITY;
    }

    /** The visible state of a block in words: open, on, down. */
    private static String describeState(BlockState s) {
        List<String> parts = new ArrayList<>();
        if (s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN)) parts.add(s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN) ? "offen" : "zu");
        if (s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED)) parts.add(s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.POWERED) ? "an" : "aus");
        if (s.hasProperty(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT)) parts.add(s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT) ? "leuchtet" : "dunkel");
        return parts.isEmpty() ? "" : PlayView.name(s) + ", " + String.join(", ", parts);
    }

    /** The place of the open container that holds this thing; a place that does not exist when none does. */
    static int slotOf(ServerPlayer p, String item) {
        List<Slot> slots = PlayView.containerSlots(p);
        for (int i = 0; i < slots.size(); i++) {
            ItemStack s = slots.get(i).getItem();
            if (!s.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString().equals(item)) return i + 1;
        }
        return slots.size() + 1;
    }

    static String take(ServerPlayer p, int slot, int count) {
        List<Slot> slots = PlayView.containerSlots(p);
        if (slots.isEmpty()) return "Nichts ist offen. Öffne erst eine Truhe mit use.";
        if (slot > slots.size()) return "Diesen Platz gibt es nicht (1 bis " + slots.size() + ").";
        Slot s = slots.get(slot - 1);
        if (!s.hasItem()) return "Platz " + slot + " ist leer.";
        ItemStack was = s.getItem().copy();
        if (count < 0 || count >= was.getCount()) {
            // a shift click, as the game does it
            p.containerMenu.clicked(s.index, 0, ClickType.QUICK_MOVE, p);
        } else {
            ItemStack taken = s.safeTake(count, count, p);
            if (!p.getInventory().add(taken) && !taken.isEmpty()) s.safeInsert(taken);
        }
        p.containerMenu.broadcastChanges();
        int moved = was.getCount() - (ItemStack.isSameItemSameComponents(s.getItem(), was) ? s.getItem().getCount() : 0);
        if (moved <= 0) return "Dein Inventar ist voll, nichts genommen.\n" + PlayView.inventory(p);
        return "Genommen: " + PlayView.name(was.copyWithCount(moved)) + ".\n" + PlayView.container(p) + "\n" + PlayView.inventory(p);
    }

    private static String put(ServerPlayer p, int slot, int count) {
        return put(p, slot, count, -1);
    }

    /** Into the open container: anywhere it fits, or into the one place a player drags it to (a pot's third field). */
    static String put(ServerPlayer p, int slot, int count, int into) {
        List<Slot> theirs = PlayView.containerSlots(p);
        if (into > 0) {
            if (into > theirs.size()) return "Das Offene hat nur " + theirs.size() + " Plätze.";
            theirs = List.of(theirs.get(into - 1));
            if (count < 0) count = 64;
        }
        if (theirs.isEmpty()) return "Nichts ist offen. Öffne erst eine Truhe mit use.";
        Slot mine = null;
        for (Slot s : p.containerMenu.slots) if (s.container instanceof Inventory && s.getContainerSlot() == slot - 1) mine = s;
        if (mine == null || !mine.hasItem()) return "In deinem Inventar ist Platz " + slot + " leer.";
        String what = PlayView.name(mine.getItem());
        if (into < 0 && (count < 0 || count >= mine.getItem().getCount())) {
            p.containerMenu.clicked(mine.index, 0, ClickType.QUICK_MOVE, p);
        } else {
            ItemStack moving = mine.getItem().split(Math.min(count, mine.getItem().getCount()));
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

    static String close(Bot b, ServerPlayer p) {
        if (p.containerMenu == p.inventoryMenu) return "Nichts ist offen.";
        p.connection.handleContainerClose(new ServerboundContainerClosePacket(p.containerMenu.containerId));
        b.openAt = null;
        return "Geschlossen.";
    }

    /** A right click on the cart or boat there: one gets in. */
    static String mount(Bot b, ServerPlayer p, BlockPos pos) {
        net.minecraft.world.entity.Entity best = null;
        for (var e : p.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.vehicle.VehicleEntity.class, new AABB(pos).inflate(2))) {
            if (best == null || p.distanceToSqr(e) < p.distanceToSqr(best)) best = e;
        }
        if (best == null) return "Dort steht kein Wagen.";
        Vec3 c = best.getBoundingBox().getCenter();
        if (p.getEyePosition().distanceTo(c) > REACH_ENTITY + 0.5) return "Zu weit weg vom Wagen.";
        face(p, c);
        p.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(best, false, InteractionHand.MAIN_HAND));
        return p.getVehicle() == best ? "Aufgestiegen." : "Du kommst nicht in den Wagen.";
    }

    static String frame(Bot b, ServerPlayer p, BlockPos pos, boolean punch) {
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

    static String hold(ServerPlayer p, int slot) {
        p.connection.handleSetCarriedItem(new ServerboundSetCarriedItemPacket(slot - 1));
        return PlayView.inventory(p);
    }

    private static String drop(ServerPlayer p, int count) {
        ItemStack hand = p.getInventory().getSelected();
        if (hand.isEmpty()) return "Deine Hand ist leer.";
        int had = hand.getCount();
        String what = PlayView.name(hand.copyWithCount(Math.min(count, had)));
        if (count >= had) {
            p.connection.handlePlayerAction(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.DROP_ALL_ITEMS, BlockPos.ZERO, Direction.DOWN));
        } else {
            for (int k = 0; k < count; k++) p.connection.handlePlayerAction(new ServerboundPlayerActionPacket(ServerboundPlayerActionPacket.Action.DROP_ITEM, BlockPos.ZERO, Direction.DOWN));
        }
        return "Fallen gelassen: " + what + ".\n" + PlayView.inventory(p);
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
        b.straight = false;
        b.step = 0;
        b.stall = 0;
        b.ticks = 0;
        b.best = Double.MAX_VALUE;
        b.limit = path.size() * 30 + 40;
        return "Du gehst zu " + items.size() + " Sachen am Boden und hebst sie auf (was dir gehört, landet im Inventar).";
    }

    static String command(ServerPlayer p, String line, String done) {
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
