package de.kronwerke.core.event;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.Text;
import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.EventData.Car;
import de.kronwerke.core.event.logic.EventData.Pos;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Hunt.Kind;
import de.kronwerke.core.event.logic.Hunt.Note;
import de.kronwerke.core.event.logic.Hunt.Runner;
import de.kronwerke.core.event.logic.Hunt.State;
import de.kronwerke.core.village.ItemSpecs;
import de.kronwerke.core.village.VillageNet;
import de.kronwerke.core.village.logic.Texts;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The scavenger hunt on a server (docs/EVENT.md): the machine of event/logic/Hunt fed with
 * where the players are, once a second, and what it says turned into train rides (moves from
 * car to car, event/EventTrains), doors, the puzzles in the boxes (event/EventPuzzles), the
 * voice chat's groups (event/EventVoice), lines, titles, sounds, the boss bar and what each
 * game shows. It is there when the server has kronwerke/event/ with an event.json; without it
 * nothing of this runs. What was done so far is written to kronwerke/event/state.json every
 * half minute, so a restart in the middle of the evening loses nobody's contacts.
 */
public final class EventMode {
    public static final Path DIR = FMLPaths.GAMEDIR.get().resolve("kronwerke").resolve("event");
    private static final Path STATE = DIR.resolve("state.json");
    /** The custom data mark of every item the hunt hands out, so it can be taken back again. */
    static final String MARK = "kronwerke_event";

    private static MinecraftServer server;
    private static Hunt hunt;
    /** The evening's own clock in milliseconds: it runs from the start, and not while paused. */
    private static long clock, lastReal;
    private static boolean paused, stopped;
    /** The phase the server last acted on, so a change made by a command is followed up like one of the clock. */
    private static Hunt.Phase seen;
    private static final Map<UUID, Track> tracks = new HashMap<>();
    private static final Map<String, ServerBossEvent> bars = new HashMap<>();
    private static List<String> sceneries = List.of();
    /** Who the hunt put into adventure mode, to be given survival back when it stops. */
    private static final java.util.Set<UUID> adventure = new java.util.HashSet<>();

    /** What the server keeps for a player beside the machine: whether they moved lately, and what the book shows of the last station. */
    private static final class Track {
        double x, y, z;
        float yaw, pitch;
        long moved = System.currentTimeMillis();
        boolean dirty = true;
        String lastView = "";
        String last = "", lastKind = "", wrong = "";
        /** When the last title went out: "Steig ein!" does not cover "Neuer Partner" of the same moment. */
        long titled;
    }

    private EventMode() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(EventNet::register);
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> start(e.getServer()));
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (ServerStoppingEvent e) -> stopping());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            EventPlay.serverTick(e.getServer());
            if (hunt == null) return;
            EventTrains.tick(e.getServer());
            EventCast.tick(e.getServer());
            EventProof.tick(e.getServer());
            EventTour.tick(e.getServer());
            EventTry.tick(e.getServer());
            EventSurvey.tick(e.getServer());
            int t = e.getServer().getTickCount();
            if (t % 20 == 0) second();
            else if (t % 5 == 0 && !stopped && !paused) {
                EventPuzzles.tick(e.getServer(), hunt, clock);
            }
            if (t % 5 == 1 && !stopped) EventFence.tick(e.getServer(), hunt);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) {
                joined(p);
                EventTry.giveBack(p);
            }
        });
        // /reload: the datapacks' stations, scenery and treasure are read again
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.OnDatapackSyncEvent e) -> {
            if (e.getPlayer() == null && hunt != null) reload();
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) left(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangeGameModeEvent e) -> {
            if (hunt != null && e.getEntity() instanceof ServerPlayer p && server != null) server.execute(() -> modeChanged(p));
        });
        EventPuzzles.listen();
        EventCast.listen();
    }

    // ---- what the commands see ----

    public static boolean on() {
        return hunt != null;
    }

    /** Whether the stations' own logic runs: the pack's tick function asks for this score, so it rests on every other server. */
    static boolean logicOn() {
        var sb = server.getScoreboard();
        var o = sb.getObjective("kw.t");
        if (o == null) return false;
        var s = sb.getPlayerScoreInfo(net.minecraft.world.scores.ScoreHolder.forNameOnly("#on"), o);
        return s != null && s.value() == 1;
    }

    /** Set at every start of the event's server: it used to be set by hand, once, and five stations are dead without it. */
    private static void switchLogicOn() {
        if (server.getScoreboard().getObjective("kw.t") != null && !logicOn()) {
            command("scoreboard players set #on kw.t 1");
            KronwerkeCore.LOGGER.info("event: the stations' logic is switched on");
        }
    }

    private static final boolean HERE = Files.isRegularFile(DIR.resolve("event.json"));

    /**
     * Whether this server is the event's (it has the hunt's event.json), also before the world is
     * up. The season's locks do not count here: whatever a station hands out may be held and used.
     */
    public static boolean here() {
        return HERE || hunt != null;
    }

    public static Hunt hunt() {
        return hunt;
    }

    public static boolean paused() {
        return paused;
    }

    public static boolean stopped() {
        return stopped;
    }

    public static long clock() {
        return clock;
    }

    public static MinecraftServer server() {
        return server;
    }

    /** The phase as the bench and the status name it: arrive, spread, pause, finale, done, stopped. */
    public static String phaseName() {
        if (hunt == null) return "off";
        if (stopped) return "stopped";
        if (paused) return "pause";
        return switch (hunt.phase()) {
            case ARRIVE -> "arrive";
            case SPREAD -> "spread";
            case FINALE -> "finale";
            case DONE -> "done";
        };
    }

    /**
     * A player played through text gave a command: somebody sits at it, as a player who moves
     * the mouse, so they are not taken for away (afk_after) while they read or think.
     */
    static void active(ServerPlayer p) {
        if (hunt == null) return;
        tracks.computeIfAbsent(p.getUUID(), k -> new Track()).moved = System.currentTimeMillis();
    }

    /** What a player does in the hunt, for the bench: the state's name, or empty for somebody not in it. */
    public static String stateOf(UUID id) {
        if (hunt == null) return "";
        Runner r = hunt.runner(id.toString());
        return r == null ? "" : hunt.state(r).name().toLowerCase(Locale.ROOT);
    }

    /** How many are in the lobby, in a box (waiting in its car or at its puzzle), in a train, at a train's open door. */
    public static int[] where() {
        int[] n = new int[4];
        if (hunt == null) return n;
        for (Runner r : hunt.runners()) {
            if (!r.online()) continue;
            switch (hunt.state(r)) {
                case RIDE -> n[2]++;
                case BOARD -> n[3]++;
                case WAIT, TOGETHER -> n[1]++;
                default -> n[0]++;
            }
        }
        return n;
    }

    /**
     * The event's files in the datapacks: data/&lt;any namespace&gt;/kronwerke_event/..., by their
     * path below kronwerke_event/ (stations/x.json, treasure.json, scenery.json, trains.json).
     * The first namespace in order wins where two carry the same file.
     */
    static Map<String, String> pack(MinecraftServer s) {
        Map<String, String> out = new java.util.TreeMap<>();
        try {
            var found = new java.util.TreeMap<>(s.getResourceManager().listResources("kronwerke_event", rl -> rl.getPath().endsWith(".json")));
            for (var e : found.entrySet()) {
                String name = e.getKey().getPath().substring("kronwerke_event/".length());
                if (out.containsKey(name)) continue;
                try (var in = e.getValue().open()) {
                    out.put(name, new String(in.readAllBytes(), StandardCharsets.UTF_8));
                }
            }
        } catch (Exception e) {
            KronwerkeCore.LOGGER.warn("event: the datapacks' event files do not read: {}", e.toString());
        }
        return out;
    }

    /** A file of the event as text: the folder's, else the datapacks'; null when neither has it. */
    static String eventFile(String name) {
        try {
            Path f = DIR.resolve(name);
            if (Files.isRegularFile(f)) return Files.readString(f, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        }
        return server == null ? null : pack(server).get(name);
    }

    static List<String> sceneries() {
        return sceneries;
    }

    // ---- the evening ----

    /**
     * The evening's world rules, set again at every start (the server's own settings would
     * bring back its difficulty): no hunger and no monsters (peaceful), no fall damage (the
     * springs and the crevasse), no mobs spawning, always the same light and steady snowfall.
     */
    private static void calm(MinecraftServer s) {
        s.setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
        var rules = s.getGameRules();
        rules.getRule(net.minecraft.world.level.GameRules.RULE_FALL_DAMAGE).set(false, s);
        rules.getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING).set(false, s);
        rules.getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false, s);
        rules.getRule(net.minecraft.world.level.GameRules.RULE_WEATHER_CYCLE).set(false, s);
        for (net.minecraft.server.level.ServerLevel l : s.getAllLevels()) {
            l.setDayTime(6000);
        }
        // snowfall that stays: the stations and the lobby lie in snowy biomes, so the world's rain falls there as snow
        s.overworld().setWeatherParameters(0, 24000, true, false);
        KronwerkeCore.LOGGER.info("event: peaceful, no fall damage, no mob spawning, noon and snowfall");
    }

    private static void start(MinecraftServer s) {
        server = s;
        if (!Files.isRegularFile(DIR.resolve("event.json"))) return;
        EventData data = EventData.read(DIR, pack(s));
        for (String p : data.problems()) KronwerkeCore.LOGGER.warn("event: {}", p);
        calm(s);
        hunt = new Hunt(data, System.nanoTime());
        seen = null;
        lastReal = System.currentTimeMillis();
        if (Files.isRegularFile(STATE)) {
            try {
                JsonObject o = JsonParser.parseString(Files.readString(STATE, StandardCharsets.UTF_8)).getAsJsonObject();
                hunt.restore(o.getAsJsonObject("hunt"));
                clock = o.get("clock").getAsLong();
                paused = o.get("paused").getAsBoolean();
                stopped = o.get("stopped").getAsBoolean();
                KronwerkeCore.LOGGER.info("event: going on where the hunt stood ({}, minute {}, {} players known)", phaseName(), clock / 60_000, hunt.runners().size());
                seen = hunt.phase();
            } catch (Exception e) {
                KronwerkeCore.LOGGER.warn("event: state.json does not read, the hunt begins anew: {}", e.toString());
            }
        }
        switchLogicOn();
        EventScenery.fromWorld(s, false);
        sceneries = EventScenery.ids();
        EventTrains.hold(s, data);
        KronwerkeCore.LOGGER.info("event: {} stations, {} travel cars, {} sceneries, {} problems", data.stations().size(), data.trains().cars().size(), sceneries.size(),
                data.problems().size());
        if (!stopped && data.rules().bench()) EventBench.start(s, phaseName());
    }

    private static void stopping() {
        // the text players leave first, so the world keeps no player file of them
        if (server != null) EventPlay.clear(server);
        if (hunt == null) return;
        // first of everything that hears of the stop: spark still runs and can save the profile
        save();
        EventBench.stop(true);
        EventPuzzles.endAll(server, hunt);
        EventVoice.clear();
        EventCast.clear();
        EventProof.clear();
        EventTour.clear();
        EventTry.clear();
        EventSurvey.clear();
        EventFence.clear();
        for (ServerBossEvent b : bars.values()) b.removeAllPlayers();
        bars.clear();
        EventTrains.release(server);
        EventTrains.clear();
        hunt = null;
        tracks.clear();
        server = null;
    }

    /** Reads the files again: the stations, the puzzles, the cars and the rules change while the evening runs. */
    public static List<String> reload() {
        EventData data = EventData.read(DIR, server == null ? Map.of() : pack(server));
        for (String p : data.problems()) KronwerkeCore.LOGGER.warn("event: {}", p);
        if (hunt == null) {
            if (server != null && Files.isRegularFile(DIR.resolve("event.json"))) {
                start(server);
                for (ServerPlayer p : server.getPlayerList().getPlayers()) joined(p);
            }
            return data.problems();
        }
        hunt.setData(data);
        EventScenery.fromWorld(server, false);
        sceneries = EventScenery.ids();
        EventTrains.hold(server, data);
        dirtyAll();
        KronwerkeCore.LOGGER.info("event: read again, {} stations, {} travel cars, {} sceneries, {} problems", data.stations().size(), data.trains().cars().size(),
                sceneries.size(), data.problems().size());
        return data.problems();
    }

    public static void begin() {
        if (hunt == null || hunt.phase() != Hunt.Phase.ARRIVE) return;
        stopped = false;
        paused = false;
        clock = 0;
        lastReal = System.currentTimeMillis();
        hunt.start(clock);
        switchLogicOn();
        for (String c : hunt.rules().onStart()) command(c);
        EventBench.phase("spread");
        everybody(p -> title(p, Text.t("event.title.start", "Los geht's!"), Text.t("event.title.start.sub", "Steig in den Zug")));
        hunt.tick(clock);
        notes();
        dirtyAll();
        save();
    }

    public static void pause(boolean on) {
        if (hunt == null || paused == on) return;
        paused = on;
        lastReal = System.currentTimeMillis();
        EventBench.phase(phaseName());
        everybody(p -> p.sendSystemMessage(Text.t(on ? "event.paused" : "event.resumed", on ? "Kurze Pause. Die Uhr steht." : "Weiter geht's!").withStyle(ChatFormatting.AQUA)));
        dirtyAll();
        save();
    }

    public static void finale() {
        if (hunt == null) return;
        if (hunt.phase() == Hunt.Phase.FINALE) {
            // a second time: open now, whoever is still missing
            hunt.open(clock);
        } else {
            hunt.finale(clock);
        }
        phaseChanged();
        notes();
        dirtyAll();
        save();
    }

    private static void phaseChanged() {
        if (seen == hunt.phase()) return;
        seen = hunt.phase();
        EventBench.phase(phaseName());
        if (seen == Hunt.Phase.FINALE) chest();
        if (seen == Hunt.Phase.DONE) opened();
    }

    /** The treasure chest appears on its plinth when the finale begins. */
    private static void chest() {
        Pos c = hunt.data().treasure().chest();
        if (c == null) return;
        var level = EventTrains.level(server, c.dim());
        var pos = net.minecraft.core.BlockPos.containing(c.x(), c.y(), c.z());
        if (level == null) return;
        // nobody may be near the lobby when the finale begins: the chunk is loaded for the chest, or it never appears
        level.getChunk(pos);
        if (!level.getBlockState(pos).isAir()) return;
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, net.minecraft.core.Direction.NORTH), 3);
        level.playSound(null, pos, SoundEvents.ENDER_CHEST_OPEN, SoundSource.BLOCKS, 0.6f, 0.8f);
    }

    /** Outside the finale there is no chest, whatever an evening before, a restart or a reset left standing. */
    private static void noChest() {
        Pos c = hunt.data().treasure().chest();
        if (c == null || !stopped && (hunt.phase() == Hunt.Phase.FINALE || hunt.phase() == Hunt.Phase.DONE)) return;
        var level = EventTrains.level(server, c.dim());
        var pos = net.minecraft.core.BlockPos.containing(c.x(), c.y(), c.z());
        if (level == null || !level.isLoaded(pos) || !level.getBlockState(pos).is(net.minecraft.world.level.block.Blocks.CHEST)) return;
        if (level.getBlockEntity(pos) instanceof net.minecraft.world.Container box) box.clearContent();
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
    }

    public static void stop() {
        if (hunt == null) return;
        stopped = true;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            takeBack(p, true);
            Runner r = hunt.runner(p.getUUID().toString());
            // the treasure's present stays with them, the evening was over
            if (r != null && r.online() && hunt.phase() != Hunt.Phase.DONE) strip(p, false);
            if (adventure.remove(p.getUUID()) && p.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.ADVENTURE) p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        }
        for (ServerBossEvent b : bars.values()) b.removeAllPlayers();
        bars.clear();
        EventPuzzles.endAll(server, hunt);
        EventVoice.clear();
        dirtyAll();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sendView(p);
        EventBench.stop(false);
        save();
    }

    public static void reset() {
        if (hunt == null) return;
        EventPlay.reset();
        EventPuzzles.endAll(server, hunt);
        EventVoice.clear();
        hunt.manual = false;
        hunt.reset(clock);
        clock = 0;
        paused = false;
        boolean wasStopped = stopped;
        stopped = false;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            takeBack(p, true);
            tracks.remove(p.getUUID());
            Runner r = hunt.runner(p.getUUID().toString());
            if (r != null && r.online()) strip(p, false);
            if (participant(p)) joined(p);
        }
        if (wasStopped && hunt.rules().bench()) EventBench.start(server, phaseName());
        else EventBench.phase("arrive");
        save();
    }

    public static void save() {
        // a test and a try are nobody's evening: after a restart the hunt is as it was before them
        if (hunt == null || EventTour.running() || EventTry.on()) return;
        JsonObject o = new JsonObject();
        o.add("hunt", hunt.save(clock));
        o.addProperty("clock", clock);
        o.addProperty("paused", paused);
        o.addProperty("stopped", stopped);
        try {
            Files.createDirectories(DIR);
            Path tmp = DIR.resolve("state.json.tmp");
            Files.writeString(tmp, new GsonBuilder().setPrettyPrinting().create().toJson(o), StandardCharsets.UTF_8);
            Files.move(tmp, STATE, java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            KronwerkeCore.LOGGER.warn("event: could not write state.json: {}", e.toString());
        }
    }

    // ---- who plays ----

    /** A player with a game who plays: not a camera, not a machine, not watching, not on the list of those who run the evening. */
    static boolean participant(ServerPlayer p) {
        if (p instanceof net.neoforged.neoforge.common.util.FakePlayer || p.connection == null) return false;
        // two people try a station out: they play, whoever they are, and nobody else
        if (EventTry.on()) return EventTry.in(p);
        // the test's bots: the stand-ins that solve by themselves, and the ones played through /kw play like anybody
        if (p instanceof de.kronwerke.core.loadtest.LoadBot) return EventBots.is(p) || EventPlay.is(p);
        if (de.kronwerke.core.camera.Camera.is(p) || p.isSpectator()) return false;
        return !excluded(p);
    }

    /**
     * The evening's door: until the time in event.json ("opens", like 2026-12-18T19:30) only
     * operators and the names in exclude get in, everybody else on the whitelist reads when.
     */
    public static Component refuse(MinecraftServer s, com.mojang.authlib.GameProfile who) {
        String opens = hunt == null ? "" : hunt.rules().opens();
        if (opens.isEmpty() || s.getPlayerList().isOp(who) || de.kronwerke.core.season.StartGate.passed(opens)) return null;
        for (String n : hunt.rules().exclude()) if (n.equalsIgnoreCase(who.getName())) return null;
        String[] when = de.kronwerke.core.season.StartGate.when(opens);
        return Component.empty()
                .append(Component.literal(title("de").equals(title("en")) ? title("de") : title("de") + " / " + title("en")).withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD))
                .append("\n\n")
                .append(Text.t("event.opens", "Die Tür geht auf " + when[0] + ".", when[0], when[1]).withStyle(ChatFormatting.WHITE))
                .append("\n")
                .append(Text.t("event.opens.listed", "Du stehst auf der Liste, bis dann!").withStyle(ChatFormatting.GRAY));
    }

    /** A name on the list of those who run the evening (exclude in event.json): never in the hunt, in whatever mode. */
    static boolean excluded(ServerPlayer p) {
        if (hunt != null) for (String n : hunt.rules().exclude()) if (n.equalsIgnoreCase(p.getGameProfile().getName())) return true;
        return false;
    }

    static Pos pos(ServerPlayer p) {
        return new Pos(p.level().dimension().location().toString(), p.getX(), p.getY(), p.getZ());
    }

    /** Who gets empty hands shortly after coming in (real time, ms): what mods hand out at a first join has no place at the hunt. */
    private static final Map<UUID, Long> emptyAt = new HashMap<>();

    static void joined(ServerPlayer p) {
        if (hunt == null || stopped || !participant(p)) return;
        Runner r = hunt.join(p.getUUID().toString(), p.getGameProfile().getName(), pos(p), clock);
        if (r.inLobby() && !EventBots.is(p)) emptyAt.put(p.getUUID(), System.currentTimeMillis() + 3000);
        Track t = tracks.computeIfAbsent(p.getUUID(), k -> new Track());
        t.dirty = true;
        t.lastView = "";
        bar(p);
        // whoever comes (back) during the evening starts in the lobby
        if (EventTry.on()) return;
        Pos lobby = hunt.rules().lobby();
        // players come into the server's own world: whoever plays is taken to the lobby of the event world, also when they come back
        if (lobby != null && r.inLobby() && !pos(p).within(lobby, 48)) {
            EventTrains.jump(p, lobby.dim(), new net.minecraft.world.phys.Vec3(lobby.x(), lobby.y(), lobby.z()), p.getYRot(), p.getXRot(), false);
        }
        if (hunt.phase() == Hunt.Phase.ARRIVE) {
            p.sendSystemMessage(line(Text.t("event.welcome", "Willkommen zur %s! Gleich geht es los. Du triffst heute viele Leute, immer zu zweit, und fährst mit dem Zug von Station zu Station. Mit %s öffnest du dein Buch.",
                    title(lang(p)), Component.keybind("key.kronwerke.journal").withStyle(ChatFormatting.GOLD))));
        }
        notes();
    }

    static void left(ServerPlayer p) {
        if (hunt == null) return;
        Runner r = hunt.runner(p.getUUID().toString());
        EventVoice.forget(p.getUUID());
        if (r == null) return;
        boolean was = r.online();
        hunt.leave(r.id, clock);
        takeBack(p, true);
        if (was && hunt.phase() != Hunt.Phase.DONE) strip(p, false);
        for (ServerBossEvent b : bars.values()) b.removePlayer(p);
        tracks.remove(p.getUUID());
        notes();
    }

    /** An admin who goes into spectator leaves the hunt, and comes back when they leave it. */
    private static void modeChanged(ServerPlayer p) {
        if (hunt == null || stopped || p.connection == null) return;
        Runner r = hunt.runner(p.getUUID().toString());
        if (p.isSpectator() && r != null && r.online()) left(p);
        else if (!p.isSpectator() && (r == null || !r.online())) joined(p);
    }

    // ---- cars ----

    /** The car of a place: "lobby" or a station's id. */
    static Car car(String place) {
        if (hunt == null) return null;
        if (place.equals("lobby")) return hunt.data().trains().lobbyCar();
        EventData.Station s = hunt.data().station(place);
        return s == null ? null : s.car();
    }

    static Car travelCar(int i) {
        List<Car> cars = hunt.data().trains().cars();
        return i >= 0 && i < cars.size() ? cars.get(i) : null;
    }

    /** Where somebody stands when a place has no car: the lobby's spawn or the station's exit point. */
    static Pos fallback(String place) {
        if (place.equals("lobby")) return hunt.rules().lobby();
        EventData.Station s = hunt.data().station(place);
        return s == null ? null : s.pos();
    }

    /** Where the player belongs right now, for one who fell off: the middle of their car, the station's exit point, the lobby. */
    private static Pos home(Runner r) {
        Hunt.Ride ride = r.ride();
        Car c = null;
        if (ride != null && !ride.boarding()) c = travelCar(ride.car());
        if (c == null && ride != null) c = car(ride.fromId());
        if (c == null && r.at() != null) {
            if (r.meeting() != null && r.meeting().together()) return r.at().def.pos();
            c = r.at().def.car();
            if (c == null) return r.at().def.pos();
        }
        if (c != null) {
            var v = EventTrains.world(c, 0, 1, 0);
            return new Pos(c.anchor().dim(), v.x, v.y, v.z);
        }
        return hunt.rules().lobby();
    }

    // ---- once a second ----

    private static void second() {
        EventTrains.seal(server, hunt.data());
        noChest();
        if (stopped) return;
        long real = System.currentTimeMillis();
        if (!paused && hunt.phase() != Hunt.Phase.ARRIVE && hunt.phase() != Hunt.Phase.DONE) clock += Math.min(5000, real - lastReal);
        lastReal = real;
        EventTrains.retry(server, hunt.data(), real);
        emptyHands(real);
        long afk = hunt.rules().afkAfter() * 1000L;
        EventData.CarShape shape = hunt.rules().car();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Runner r = hunt.runner(p.getUUID().toString());
            if (r == null || !r.online()) continue;
            Track t = tracks.computeIfAbsent(p.getUUID(), k -> new Track());
            if (Math.abs(p.getX() - t.x) + Math.abs(p.getZ() - t.z) + Math.abs(p.getY() - t.y) > 0.2 || Math.abs(p.getYRot() - t.yaw) + Math.abs(p.getXRot() - t.pitch) > 2) {
                t.moved = real;
                t.x = p.getX();
                t.y = p.getY();
                t.z = p.getZ();
                t.yaw = p.getYRot();
                t.pitch = p.getXRot();
            }
            hunt.move(r.id, pos(p), real - t.moved < afk, clock);
            // in the boxes and the trains nobody breaks or places blocks
            if (p.gameMode.getGameModeForPlayer() == net.minecraft.world.level.GameType.SURVIVAL && !EventBots.is(p)) {
                p.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
                adventure.add(p.getUUID());
            }
            // a train waiting at its door: is the player in its car (no car there: as good as in it)
            Hunt.Ride ride = r.ride();
            if (ride != null && ride.boarding()) {
                boolean in;
                if (ride.from == null) in = hunt.data().trains().lobbyCars().isEmpty() || lobbyCarOf(p) != null;
                else in = ride.from.def.car() == null || EventTrains.inside(ride.from.def.car(), shape, p);
                hunt.inCar(r.id, in || EventBots.is(p));
            }
            // fell off a box or out of a car into the void
            Pos home = home(r);
            if (home != null && home.dim().equals(pos(p).dim()) && p.getY() < home.y() - 24 && !EventTrains.moving(p.getUUID())) {
                EventTrains.jump(p, home.dim(), new net.minecraft.world.phys.Vec3(home.x(), home.y(), home.z()), p.getYRot(), p.getXRot(), false);
            }
        }
        if (!paused) hunt.tick(clock);
        // the lines of this second first, then what a new phase brings (the treasure opening)
        notes();
        phaseChanged();
        bars();
        doors();
        voice();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Runner r = hunt.runner(p.getUUID().toString());
            if (r == null || !r.online()) continue;
            Track t = tracks.get(p.getUUID());
            if (t != null && (t.dirty || server.getTickCount() % 200 == 0 || hunt.state(r) == State.BOARD)) sendView(p);
        }
        EventBots.second(hunt, clock);
        EventCast.second(server);
        if (server.getTickCount() % 600 == 0) save();
    }

    /** Who stands at which personal exit: door key to the name over it. */
    private static final Map<String, String> labels = new HashMap<>();

    /**
     * The doors of the cars (their places come from the car's shape): a station's entry opens
     * while its train waits to be boarded; when a group is together, each member's own exit
     * opens (the first's on one side, the second's on the other, a third's is the entry), with
     * the name over it, and closes again once they are out. The lobby's cars open their entries
     * while a train waits there, and every door for the finale.
     */
    private static void doors() {
        EventData.CarShape shape = hunt.rules().car();
        java.util.Set<String> boarding = new java.util.HashSet<>();
        for (Hunt.Ride ride : hunt.rides()) if (ride.boarding()) boarding.add(ride.fromId());
        for (Hunt.Place p : hunt.places()) {
            EventData.Station s = p.def;
            Car car = s.car();
            boolean entry = boarding.contains(s.id());
            String[] exitName = new String[shape.exits().size()];
            Hunt.Meeting m = p.meeting();
            if (car != null && m != null && m.together() && clock - m.togetherSince() < 120_000) {
                for (Runner r : m.members()) {
                    ServerPlayer pl = player(r);
                    boolean out = pl == null || (clock - m.togetherSince() >= 3000 && !EventTrains.inside(car, shape, pl));
                    if (out) continue;
                    if (spawn(m, r) != null) continue;
                    int role = m.role(r.id);
                    if (role < exitName.length) exitName[role] = r.name;
                    else entry = true;
                }
            }
            List<EventData.Door> entryDoors = new ArrayList<>(s.doors());
            if (car != null) entryDoors.add(EventTrains.door(car, shape, shape.entry()));
            EventTrains.door(server, s.id() + ":entry", entryDoors, entry);
            if (car == null) continue;
            for (int i = 0; i < exitName.length; i++) {
                String key = s.id() + ":exit" + i;
                EventTrains.door(server, key, List.of(EventTrains.door(car, shape, shape.exits().get(i))), exitName[i] != null || boarding.contains(s.id()));
                String want = exitName[i];
                if (!java.util.Objects.equals(labels.get(key), want)) {
                    EventTrains.label(server, key, car, shape, shape.exits().get(i), want);
                    if (want == null) labels.remove(key);
                    else labels.put(key, want);
                }
            }
        }
        boolean lobbyBoard = boarding.contains("lobby"), finale = hunt.phase() == Hunt.Phase.FINALE || hunt.phase() == Hunt.Phase.DONE;
        List<Car> lobby = hunt.data().trains().lobbyCars();
        for (int j = 0; j < lobby.size(); j++) {
            Car car = lobby.get(j);
            EventTrains.door(server, "lobby" + j + ":entry", List.of(EventTrains.door(car, shape, shape.entry())), lobbyBoard || finale);
            List<EventData.Door> exits = new ArrayList<>();
            for (int a : shape.exits()) exits.add(EventTrains.door(car, shape, a));
            EventTrains.door(server, "lobby" + j + ":exits", exits, finale);
        }
        if (!hunt.data().trains().lobbyDoors().isEmpty()) EventTrains.door(server, "lobby:extra", hunt.data().trains().lobbyDoors(), lobbyBoard || finale);
    }

    /** The lobby car the player stands in, or null. */
    static Car lobbyCarOf(ServerPlayer p) {
        for (Car c : hunt.data().trains().lobbyCars()) if (EventTrains.inside(c, hunt.rules().car(), p)) return c;
        return null;
    }

    /** Who talks with whom: a box's meeting or a train is a group of its own, the lobby is open air. */
    private static void voice() {
        if (!hunt.rules().voice() || !EventVoice.there()) return;
        Map<UUID, String> wanted = new HashMap<>();
        Map<String, String> names = new HashMap<>();
        for (Runner r : hunt.runners()) {
            if (!r.online()) continue;
            String key = voiceKey(r);
            if (key == null) continue;
            wanted.put(UUID.fromString(r.id), key);
            names.putIfAbsent(key, voiceName(r));
        }
        EventVoice.update(wanted, k -> names.getOrDefault(k, k));
    }

    /** What that group is called in the voice chat's panel, which cuts after 16 letters: "Station 09", "Zug 3 nach 09". */
    private static String voiceName(Runner r) {
        Hunt.Ride ride = r.ride();
        String to = r.meeting() == null ? "" : r.meeting().place().def.id();
        if (ride != null && !ride.boarding()) return "Zug " + ride.number + (to.isEmpty() ? "" : " nach " + to);
        return r.at() != null ? "Station " + r.at().def.id() : to.isEmpty() ? "Zug" : "Station " + to;
    }

    /** The group the player talks in: their train, the box of their meeting or station; null for the open air (the lobby). */
    static String voiceKey(Runner r) {
        Hunt.Ride ride = r.ride();
        // a train can carry more than one group: each hears only the people it travels to meet
        if (ride != null && !ride.boarding()) return "zug" + ride.number + (r.meeting() != null ? "_treffen" + r.meeting().number : "_frei");
        if (ride != null && ride.from != null) return "station_" + ride.fromId();
        if (r.at() != null) return r.meeting() != null && r.meeting().place() == r.at() ? "treffen" + r.meeting().number : "station_" + r.at().def.id();
        return null;
    }

    private static ServerPlayer player(Runner r) {
        return server.getPlayerList().getPlayer(UUID.fromString(r.id));
    }

    // ---- what the machine says, said to the players ----

    /** Lines of the machine now (a puzzle in the box solved between two seconds). */
    static void notesNow() {
        notes();
        dirtyAll();
    }

    private static void notes() {
        if (hunt == null) return;
        for (Note n : hunt.drain()) {
            Track t = tracks.computeIfAbsent(UUID.fromString(n.player()), k -> new Track());
            t.dirty = true;
            ServerPlayer p = server.getPlayerList().getPlayer(UUID.fromString(n.player()));
            Runner r = hunt.runner(n.player());
            if (p == null || r == null) continue;
            for (Runner o : hunt.partners(r)) {
                Track ot = tracks.get(UUID.fromString(o.id));
                if (ot != null) ot.dirty = true;
            }
            try {
                say(p, r, n, t);
            } catch (RuntimeException e) {
                KronwerkeCore.LOGGER.warn("event: could not tell {} about {}: {}", r.name, n.kind(), e.toString());
            }
        }
    }

    private static void say(ServerPlayer p, Runner r, Note n, Track t) {
        String lang = lang(p);
        Hunt.Meeting m = r.meeting();
        EventData.CarShape shape = hunt.rules().car();
        switch (n.kind()) {
            case PAIRED, TRIO -> {
                t.wrong = "";
                MutableComponent who = names(hunt.partners(r));
                String station = m == null ? "" : Texts.pick(m.place().def.name(), lang);
                List<Runner> ps = hunt.partners(r);
                if (EventTry.on()) break;
                title(p, Text.t("event.title.paired", "Neuer Partner"), ps.size() == 1 ? gold(ps.get(0).name) : Text.t("event.title.trio", "Ihr seid zu dritt"));
                t.titled = System.currentTimeMillis();
                p.sendSystemMessage(line(Text.t(n.kind() == Kind.TRIO ? "event.trio" : "event.paired",
                        n.kind() == Kind.TRIO ? "Neue Runde! Du stößt zu %s, ihr seid zu dritt. Station: %s" : "Neue Runde! Dein Partner: %s. Station: %s", who,
                        gold(station))));
                sound(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2f);
            }
            case TRIO_JOINED -> p.sendSystemMessage(line(Text.t("event.trio.joined", "%s kommt dazu, ihr seid zu dritt.", gold(n.text()))));
            case BOARD -> {
                // tried out alone: no train waits, they are brought back in a moment
                if (EventTry.on()) break;
                boolean lobby = n.text().equals("lobby");
                p.sendSystemMessage(line(Text.t(lobby ? "event.board.lobby" : "event.board", lobby ? "Dein Zug wartet am Bahnsteig. Steig ein!" : "Die Tür ist offen. Steig in den Zug!")));
                if (System.currentTimeMillis() - t.titled > 3000) {
                    title(p, Text.t("event.title.board", "Steig ein!"), lobby ? Text.t("event.title.board.lobby", "Dein Zug wartet am Bahnsteig") : Text.t("event.title.board.sub", "Die Tür ist offen"));
                }
                sound(p, SoundEvents.BELL_BLOCK, 0.4f, 1.6f);
            }
            case DEPART -> {
                String[] parts = n.text().split("\\|");
                // what the box handed out stays in the box
                EventData.Station left = hunt.data().station(parts[0]);
                if (left != null) takeItems(p, left.meta().takeBack());
                takeBack(p, false);
                strip(p, true);
                Car from = parts[0].equals("lobby") ? lobbyCarOf(p) : car(parts[0]);
                Car to = travelCar(Integer.parseInt(parts[1]));
                EventTrains.move(p, from, to, shape, null);
            }
            case ARRIVE -> {
                String[] parts = n.text().split("\\|");
                int travel = Integer.parseInt(parts[0]);
                Car from = travelCar(travel);
                Car to = car(parts[1]);
                List<Car> lobby = hunt.data().trains().lobbyCars();
                // back in the lobby: the trains spread over its platform's cars
                if (parts[1].equals("lobby") && !lobby.isEmpty()) to = lobby.get(Math.floorMod(travel < 0 ? r.id.hashCode() : travel, lobby.size()));
                EventTrains.move(p, from, to, shape, fallback(parts[1]));
                if (m != null && !m.together() && !parts[1].equals("lobby")) {
                    var partners = hunt.partners(r);
                    p.sendSystemMessage(line(partners.size() > 1
                            ? Text.t("event.arrived.more", "Angekommen! %s sind gleich da, dann geht die Tür auf.", names(partners))
                            : Text.t("event.arrived", "Angekommen! %s ist gleich da, dann geht die Tür auf.", names(partners))));
                }
                sound(p, SoundEvents.NOTE_BLOCK_BELL.value(), 1.0f);
            }
            case TOGETHER -> {
                // nothing from the station before helps at this one
                strip(p, true);
                give(p, r);
                // a box split in halves: each steps out on their own side
                EventData.Spawn sp = m == null ? null : spawn(m, r);
                if (sp != null) {
                    Pos o = m.place().def.origin();
                    EventTrains.move(p, null, null, shape, new Pos(o.dim(), o.x() + sp.x(), o.y() + sp.y(), o.z() + sp.z()));
                }
                // a subtitle wider than the screen is cut at both sides: a trio's two names go to the chat line below instead
                List<Runner> ps = hunt.partners(r);
                title(p, Text.t("event.title.together", "Gefunden!"), ps.size() == 1 ? gold(ps.get(0).name) : Text.t("event.title.trio", "Ihr seid zu dritt"));
                p.sendSystemMessage(line(Text.t("event.together", "Nur du siehst das, erzähl es deinem Partner:")));
                p.sendSystemMessage(Component.literal("  " + piece(r, lang)).withStyle(ChatFormatting.WHITE));
                if (m != null && m.riddle().type() == EventData.Type.ANSWER) {
                    p.sendSystemMessage(Text.t("event.answer.how", "Eure Antwort: %s oder im Buch.", command("/jagd antwort ", "/jagd antwort ...")).withStyle(ChatFormatting.GRAY));
                } else {
                    p.sendSystemMessage(Text.t("event.solve.here", "Geschafft, aber nichts passiert? %s", button("/jagd fertig", Text.t("event.done.button", "[Prüfen]"))).withStyle(ChatFormatting.GRAY));
                }
                sound(p, SoundEvents.PLAYER_LEVELUP, 0.4f, 1.4f);
            }
            case HINT_READY -> p.sendSystemMessage(line(Text.t(n.text().equals("0") ? "event.hint.ready" : "event.hint2.ready",
                    n.text().equals("0") ? "Knifflig? Ein Tipp liegt bereit: %s" : "Ein zweiter Tipp liegt bereit: %s", button("/jagd tipp", Text.t("event.hint.button", "[Tipp zeigen]")))));
            case HINT -> {
                int i = Integer.parseInt(n.text());
                if (m != null && i < m.riddle().hints().size()) {
                    p.sendSystemMessage(line(Text.t("event.hint", "Tipp: %s", Component.literal(fill(m, r, m.riddle().hints().get(i), lang)).withStyle(ChatFormatting.WHITE))));
                }
            }
            case WRONG -> {
                t.wrong = n.text();
                p.sendSystemMessage(Text.t("event.wrong", "%s, leider nicht. Versucht es weiter!", Component.literal(n.text()).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
                sound(p, SoundEvents.NOTE_BLOCK_BASS.value(), 0.8f);
            }
            case SKIP_READY -> p.sendSystemMessage(line(Text.t("event.skip.ready", "Hängt ihr fest? Ihr könnt auch ohne Lösung weiterfahren: %s",
                    button("/jagd weiter", Text.t("event.skip.button", "[Weiterfahren]")))));
            case SKIP_WISH -> {
                p.sendSystemMessage(line(Text.t("event.skip.wish", "%s möchte weiterfahren. Du auch? %s", gold(n.text()),
                        button("/jagd weiter", Text.t("event.skip.button", "[Weiterfahren]")))));
                sound(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.0f);
            }
            case SOLVED, SOLUTION, SKIPPED -> {
                EventPuzzles.solved(server, n.text().substring(0, n.text().lastIndexOf('#')));
                takeBack(p, false);
                t.lastKind = n.kind() == Kind.SOLVED ? "solved" : "solution";
                t.last = solution(n.text(), n.player(), lang);
                t.wrong = "";
                if (n.kind() == Kind.SOLVED) {
                    title(p, Text.t("event.title.solved", "Gelöst!"), Text.t("event.contacts", "Kontakte: %s", r.contacts()));
                    sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.35f, 1.0f);
                } else if (n.kind() == Kind.SKIPPED) {
                    p.sendSystemMessage(line(t.last.isEmpty() ? Text.t("event.skip.done.none", "Weiter geht's! Das zählt trotzdem.")
                            : Text.t("event.skip.done", "Weiter geht's! Die Lösung war: %s. Das zählt trotzdem.", gold(t.last.replaceAll("[.!]+$", "")))));
                } else {
                    p.sendSystemMessage(line(t.last.isEmpty() ? Text.t("event.solution.none", "Die Zeit ist um. Das zählt trotzdem!")
                            : Text.t("event.solution", "Die Zeit ist um. Die Lösung war: %s. Das zählt trotzdem!", gold(t.last.replaceAll("[.!]+$", "")))));
                }
            }
            case PARTNER_LOST -> {
                takeBack(p, false);
                p.sendSystemMessage(line(Text.t("event.partner.lost", "Dein Partner schafft es gerade nicht. Du fährst weiter und bekommst jemand Neues.")));
            }
            case TOO_LATE -> p.sendSystemMessage(line(Text.t("event.too.late", "Das hat zu lange gedauert. Du bekommst gleich einen neuen Partner.")));
            case LOOKING -> p.sendSystemMessage(Text.t("event.looking", "Gerade ist niemand frei. Der Zug fährt weiter, bis jemand frei wird.").withStyle(ChatFormatting.GRAY));
            case FINALE -> {
                givePiece(p, r, lang);
                title(p, Text.t("event.title.finale", "Finale"), Text.t("event.title.finale.sub", "Alle Züge fahren zum Schatz"));
                p.sendSystemMessage(line(Text.t("event.finale", "Alle Züge fahren jetzt zurück zur Lobby. Dein letztes Stück: %s. Bring es zum Schatz!", gold(word(r, lang).replaceAll("[.,;:!?]+$", "")))));
                String where = Texts.pick(hunt.data().treasure().where(), lang);
                if (!where.isEmpty()) p.sendSystemMessage(line(Component.literal(where)));
                sound(p, SoundEvents.BEACON_ACTIVATE, 0.4f, 1.0f);
            }
            case DELIVERED -> {
                takePiece(p);
                List<Runner> missing = hunt.missing();
                if (missing.isEmpty()) p.sendSystemMessage(line(Text.t("event.delivered.last", "Du bringst das letzte Stück!")));
                else p.sendSystemMessage(line(Text.t("event.delivered", "Dein Stück liegt beim Schatz. Es fehlen noch %s.", missing.size())));
                sound(p, SoundEvents.AMETHYST_BLOCK_RESONATE, 1.0f);
            }
            case OPEN -> {
            }
        }
    }

    /** The treasure is open: everybody sees it, the sentence of all pieces is read, the data's commands run. */
    private static void opened() {
        EventData.Treasure tr = hunt.data().treasure();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Runner r = hunt.runner(p.getUUID().toString());
            if (r == null || !r.online()) continue;
            String lang = lang(p);
            takePiece(p);
            title(p, Text.t("event.title.open", "Geschafft!"), Text.t("event.title.open.sub", "Der Schatz ist offen"));
            String words = sentence(lang);
            if (!words.isEmpty()) p.sendSystemMessage(line(Component.literal(words).withStyle(ChatFormatting.GOLD)));
            String text = Texts.pick(tr.opened(), lang);
            if (!text.isEmpty()) p.sendSystemMessage(line(Component.literal(text)));
            p.sendSystemMessage(line(Text.t("event.open.contacts", "Du hast heute %s Leute getroffen. Danke fürs Mitspielen!", gold(String.valueOf(r.contacts())))));
            if (!tr.reward().isEmpty()) {
                ItemStack s = ItemSpecs.stack(tr.reward());
                if (s != null && !p.getInventory().add(s)) p.drop(s, false);
            }
            sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.35f, 0.8f);
        }
        for (String c : tr.onOpen()) command(c);
        save();
    }

    /** The sentence every piece's word belongs to; with more players than words, words are carried twice. */
    static String sentence(String lang) {
        List<JsonElement> words = hunt.data().treasure().pieces();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < words.size(); i++) b.append(i == 0 ? "" : " ").append(Texts.pick(words.get(i), lang));
        return b.toString();
    }

    static String word(Runner r, String lang) {
        List<JsonElement> words = hunt.data().treasure().pieces();
        if (r.piece() < 0 || words.isEmpty()) return "";
        return Texts.pick(words.get(r.piece() % words.size()), lang);
    }

    /** A text of the puzzle with this visit's values in it ({code}, {color1}, {mine}, ...). */
    static String fill(Hunt.Meeting m, Runner r, JsonElement text, String lang) {
        if (text == null) return "";
        return m.puzzle().text(Texts.pick(text, lang), m.role(r.id), e -> Texts.pick(e, lang));
    }

    /** The player's piece of the riddle: theirs alone. With three at a riddle of two pieces, the third shares the first's. */
    static String piece(Runner r, String lang) {
        Hunt.Meeting m = r.meeting();
        if (m == null || !m.together()) return "";
        EventData.Piece pd = pieceDef(r);
        return pd == null ? "" : fill(m, r, pd.text(), lang);
    }

    private static EventData.Piece pieceDef(Runner r) {
        Hunt.Meeting m = r.meeting();
        if (m == null) return null;
        List<EventData.Piece> ps = m.riddle().pieces();
        if (ps.isEmpty()) return null;
        int role = m.role(r.id);
        return ps.get(role < ps.size() ? role : role % ps.size());
    }

    /** The solution of a riddle named "station#index", for the book and the line. */
    private static String solution(String which, String player, String lang) {
        int hash = which.lastIndexOf('#');
        Hunt.Place place = hash < 0 ? null : hunt.place(which.substring(0, hash));
        if (place == null) return "";
        int i = Integer.parseInt(which.substring(hash + 1));
        if (i >= place.def.riddles().size()) return "";
        EventData.Riddle rd = place.def.riddles().get(i);
        String s = Texts.pick(rd.solution(), lang);
        // the solution with this visit's values ({route}, {code}, ...), as the puzzle had them
        de.kronwerke.core.event.logic.Puzzle pz = hunt.lastPuzzle(player);
        if (pz != null && pz.riddle == rd) {
            if (!s.isEmpty()) return pz.text(s, hunt.lastRole(player), e -> Texts.pick(e, lang));
            if (!rd.answers().isEmpty()) return pz.fill(rd.answers().get(0));
        }
        return s.isEmpty() && !rd.answers().isEmpty() && !rd.answers().get(0).contains("{") ? rd.answers().get(0) : s;
    }

    // ---- items ----

    static ItemStack marked(ItemStack s, Component name) {
        CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.putBoolean(MARK, true));
        if (name != null) s.set(DataComponents.CUSTOM_NAME, name.copy().withStyle(s2 -> s2.withItalic(false).withColor(ChatFormatting.GOLD)));
        return s;
    }

    static boolean isMarked(ItemStack s) {
        CustomData d = s.get(DataComponents.CUSTOM_DATA);
        return d != null && d.copyTag().getBoolean(MARK);
    }

    /** The item that belongs to the player's piece, if the riddle hands one out. */
    private static void give(ServerPlayer p, Runner r) {
        EventData.Piece piece = pieceDef(r);
        if (piece == null || piece.give().isEmpty()) return;
        ItemStack s = ItemSpecs.stack(piece.give());
        if (s == null) {
            KronwerkeCore.LOGGER.warn("event: the piece's item {} does not exist", piece.give());
            return;
        }
        s.setCount(Math.max(1, piece.count()));
        if (!p.getInventory().add(marked(s, null))) p.drop(s, false);
    }

    private static void givePiece(ServerPlayer p, Runner r, String lang) {
        String item = hunt.rules().pieceItem();
        if (item.isEmpty()) return;
        ItemStack s = ItemSpecs.stack(item);
        if (s == null) return;
        String w = word(r, lang);
        // the word alone ("einen") reads like a cut-off name: in quotes, with its place in the sentence
        int all = hunt.data().treasure().pieces().size();
        marked(s, w.isEmpty() ? Text.t("event.piece.name", "Letztes Stück")
                : Text.t("event.piece.word", "Letztes Stück: \u201E%s\u201C (Wort %s von %s)", w.replaceAll("[.,;:!?]+$", ""), r.piece() % all + 1, all));
        CustomData.update(DataComponents.CUSTOM_DATA, s, tag -> tag.putBoolean(MARK + "_piece", true));
        if (!p.getInventory().add(s)) p.drop(s, false);
    }

    private static void takePiece(ServerPlayer p) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            CustomData d = inv.getItem(i).get(DataComponents.CUSTOM_DATA);
            if (d != null && d.copyTag().getBoolean(MARK + "_piece")) inv.setItem(i, ItemStack.EMPTY);
        }
    }

    /** Where a member steps out in a box split in halves: their role's spawn (a third without one goes with the first), or null. */
    static EventData.Spawn spawn(Hunt.Meeting m, Runner r) {
        var spawns = m.place().def.meta().spawns();
        if (spawns.isEmpty()) return null;
        String role = String.valueOf((char) ('A' + Math.min(2, m.role(r.id))));
        EventData.Spawn sp = spawns.get(role);
        return sp != null ? sp : spawns.get("A");
    }

    /** Every stack of these items out of the player's inventory (what a box handed out or let them pick up). */
    static void takeItems(ServerPlayer p, List<String> ids) {
        if (ids.isEmpty()) return;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty()) continue;
            String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
            if (ids.contains(id)) inv.setItem(i, ItemStack.EMPTY);
        }
        if (p.containerMenu != null && ids.contains(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(p.containerMenu.getCarried().getItem()).toString())) {
            p.containerMenu.setCarried(ItemStack.EMPTY);
        }
    }

    /** In the lobby: everything that is not the hunt's own goes (the books and packages mods give at a first join). */
    private static void emptyHands(long real) {
        if (emptyAt.isEmpty()) return;
        for (var it = emptyAt.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.getValue() > real) continue;
            it.remove();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            Runner r = hunt.runner(e.getKey().toString());
            if (p == null || r == null || !r.inLobby()) continue;
            strip(p, true);
            var inv = p.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) if (!inv.getItem(i).isEmpty() && !isMarked(inv.getItem(i))) inv.setItem(i, ItemStack.EMPTY);
        }
    }

    /** No open screen, nothing in the crafting grid or on the mouse: it goes back into the inventory, where it is seen. */
    static void closeAll(ServerPlayer p) {
        if (p.containerMenu != p.inventoryMenu) p.closeContainer();
        p.inventoryMenu.removed(p);
    }

    /**
     * Empty hands: everything goes that the hunt did not mark, whatever station it came from, also
     * what was crafted from it, lay in the crafting grid or in a pot that was still open. On a
     * server that has the hunt beside a world of its own only what is listed (take_back) goes.
     */
    static void strip(ServerPlayer p, boolean keepMarked) {
        if (!de.kronwerke.core.link.Role.standalone() || EventBots.is(p)) return;
        closeAll(p);
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (!inv.getItem(i).isEmpty() && !(keepMarked && isMarked(inv.getItem(i)))) inv.setItem(i, ItemStack.EMPTY);
        p.inventoryMenu.broadcastChanges();
    }

    /** What somebody has now is theirs, the emptying after a join passes them by. */
    static void keepHands(ServerPlayer p) {
        emptyAt.remove(p.getUUID());
        adventure.remove(p.getUUID());
    }

    /** The mode a player chose: the adventure the hunt put them into is not theirs. */
    static net.minecraft.world.level.GameType ownMode(ServerPlayer p) {
        var now = p.gameMode.getGameModeForPlayer();
        return now == net.minecraft.world.level.GameType.ADVENTURE && adventure.contains(p.getUUID()) ? net.minecraft.world.level.GameType.SURVIVAL : now;
    }

    /** EventTry: these players at that station now, without the evening and its trains; null when it worked, else why not. */
    static String tryOut(List<String> ids, String station) {
        paused = false;
        stopped = false;
        clock = 0;
        lastReal = System.currentTimeMillis();
        hunt.manual = true;
        hunt.start(clock);
        seen = hunt.phase();
        switchLogicOn();
        String why = hunt.visit(ids, station, clock);
        notes();
        dirtyAll();
        return why;
    }

    /** Takes back what the hunt handed out for a station; with all, the last piece too. */
    static void takeBack(ServerPlayer p, boolean all) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.isEmpty() || !isMarked(s)) continue;
            CompoundTag tag = s.get(DataComponents.CUSTOM_DATA).copyTag();
            if (!all && tag.getBoolean(MARK + "_piece")) continue;
            inv.setItem(i, ItemStack.EMPTY);
        }
        if (p.containerMenu != null && isMarked(p.containerMenu.getCarried())) p.containerMenu.setCarried(ItemStack.EMPTY);
    }

    // ---- what the game shows ----

    /** The group's corner and book are drawn anew within the second. */
    static void dirty(Hunt.Meeting m) {
        for (Runner r : m.members()) {
            Track t = tracks.get(UUID.fromString(r.id));
            if (t != null) t.dirty = true;
        }
    }

    private static void dirtyAll() {
        tracks.values().forEach(t -> t.dirty = true);
    }

    static JsonObject view(ServerPlayer p) {
        return view(p, lang(p));
    }

    /**
     * What the player's game shows, in that language (a commentator who follows them reads it in
     * their own). A key that changes how the world looks (not what the player reads) belongs in
     * EventCast.SHOWN too, so the commentator's camera sees the same.
     */
    static JsonObject view(ServerPlayer p, String lang) {
        JsonObject o = new JsonObject();
        Runner r = hunt == null ? null : hunt.runner(p.getUUID().toString());
        if (hunt == null || stopped || r == null || !r.online()) {
            o.addProperty("on", false);
            return o;
        }
        Track t = tracks.computeIfAbsent(p.getUUID(), k -> new Track());
        State st = hunt.state(r);
        o.addProperty("on", true);
        o.addProperty("title", title(lang));
        o.addProperty("phase", phaseName());
        o.addProperty("state", st.name().toLowerCase(Locale.ROOT));
        o.addProperty("minute", clock / 60_000);
        o.addProperty("finale_at", hunt.rules().finaleAt());
        o.addProperty("contacts", r.contacts());
        JsonArray met = new JsonArray();
        for (String id : r.met()) {
            Runner x = hunt.runner(id);
            if (x != null) met.add(x.name);
        }
        o.add("met", met);
        o.addProperty("stations", r.solved() + r.helped());
        Hunt.Meeting m = r.meeting();
        JsonArray partners = new JsonArray();
        JsonArray there = new JsonArray();
        for (Runner x : hunt.partners(r)) {
            partners.add(x.name);
            if (m != null && m.arrived(x.id)) there.add(x.name);
        }
        o.add("partners", partners);
        o.add("there", there);
        JsonArray fellows = new JsonArray();
        for (Runner x : hunt.fellows(r)) fellows.add(x.name);
        o.add("fellows", fellows);
        Hunt.Ride ride = r.ride();
        if (ride != null) {
            o.addProperty("ride_s", ride.boarding() ? 0 : Math.max(0, (clock - r.rideSince()) / 1000));
            if (ride.boarding()) {
                long limit = (ride.from == null ? hunt.rules().lobbyBoardTimeout() : hunt.rules().boardTimeout()) * 1000L;
                o.addProperty("board_in", Math.max(0, (limit - (clock - ride.created())) / 1000));
            }
            Car c = travelCar(ride.car());
            if (!ride.boarding() && c != null && hunt.rules().scenery() && !sceneries.isEmpty()) {
                JsonObject sc = new JsonObject();
                sc.addProperty("id", sceneries.get(Math.floorMod(ride.number, sceneries.size())));
                sc.addProperty("speed", hunt.rules().sceneSpeed());
                sc.add("car", c.json());
                sc.addProperty("lane", hunt.rules().car().halfWidth() + 1);
                o.add("scenery", sc);
            }
        }
        if (m != null) {
            o.addProperty("station", Texts.pick(m.place().def.name(), lang));
            o.addProperty("puzzle", m.riddle().type().name().toLowerCase(Locale.ROOT));
            o.addProperty("piece", piece(r, lang));
            EventData.Piece pd = m.together() ? pieceDef(r) : null;
            if (pd != null && !pd.give().isEmpty()) o.addProperty("piece_item", pd.give());
            if (pd != null) {
                // the lines of the piece that stand for a condition: boxes in the book, ticked when it holds
                String text = piece(r, lang);
                JsonArray tasks = new JsonArray(), done = new JsonArray();
                for (JsonObject c : m.puzzle().conditions()) {
                    if (!c.has("line")) continue;
                    String line = fill(m, r, new com.google.gson.JsonPrimitive("{" + c.get("line").getAsString() + "}"), lang);
                    if (!text.contains("- " + line)) continue;
                    tasks.add(line);
                    if (EventPuzzles.doneLines(m.place().def.id()).contains(c.get("line").getAsString())) done.add(line);
                }
                if (!tasks.isEmpty()) {
                    o.add("tasks", tasks);
                    o.add("done", done);
                }
            }
            if (m.together()) {
                EventData.Extra ex = m.riddle().extra();
                if (ex.goal() != null) o.addProperty("goal", fill(m, r, ex.goal(), lang));
                int[] pr = ex.progress() ? EventPuzzles.progress(m.place().def.id()) : null;
                if (pr != null) {
                    o.addProperty("right", pr[0]);
                    o.addProperty("right_of", pr[1]);
                }
                long skip = hunt.skipIn(m, clock);
                if (skip >= 0) o.addProperty("skip_in", skip);
                o.addProperty("skip_wish", m.wantsSkip(r.id));
            }
            o.addProperty("hint_ready", m.hintReady());
            JsonArray hints = new JsonArray();
            for (int i = 0; i < m.hintsTaken() && i < m.riddle().hints().size(); i++) hints.add(fill(m, r, m.riddle().hints().get(i), lang));
            o.add("hints", hints);
            if (hints.size() > 0) o.addProperty("hint", hints.get(hints.size() - 1).getAsString());
            if (m.together()) {
                long left = hunt.solutionAt(m.place()) * 1000L - (clock - m.togetherSince());
                o.addProperty("solution_in", Math.max(0, left / 1000));
                int next = m.hintsReady();
                if (next < Math.min(2, m.riddle().hints().size())) {
                    long hint = hunt.hintAt(m.place(), next) * 1000L - (clock - m.togetherSince());
                    o.addProperty("hint_in", Math.max(0, hint / 1000));
                }
            }
        }
        o.addProperty("wrong", t.wrong);
        o.addProperty("last", t.last);
        o.addProperty("last_kind", t.lastKind);
        if (r.finale()) {
            o.addProperty("word", word(r, lang));
            o.addProperty("missing", hunt.missing().size());
            // where the treasure stands, in the players' words: nobody is meant to search the lobby for it
            String where = Texts.pick(hunt.data().treasure().where(), lang);
            if (!where.isEmpty()) o.addProperty("where", where);
        }
        if (hunt.phase() == Hunt.Phase.DONE) {
            o.addProperty("open", true);
            o.addProperty("sentence", sentence(lang));
            o.addProperty("opened", Texts.pick(hunt.data().treasure().opened(), lang));
        }
        return o;
    }

    static void sendView(ServerPlayer p) {
        Track t = tracks.computeIfAbsent(p.getUUID(), k -> new Track());
        t.dirty = false;
        if (p.connection == null || !p.connection.hasChannel(EventNet.View.TYPE)) return;
        JsonObject v = view(p);
        String s = v.toString();
        if (s.equals(t.lastView)) return;
        t.lastView = s;
        PacketDistributor.sendToPlayer(p, new EventNet.View(VillageNet.pack(v)));
    }

    /** Opens the book in the player's game. */
    public static void openBook(ServerPlayer p) {
        // a commentator's game shows the followed player's train, not a book of their own
        if (EventCast.casting(p)) return;
        JsonObject v = view(p);
        v.addProperty("open_book", System.nanoTime());
        if (p.connection.hasChannel(EventNet.View.TYPE)) PacketDistributor.sendToPlayer(p, new EventNet.View(VillageNet.pack(v)));
    }

    // ---- the boss bar ----

    private static void bar(ServerPlayer p) {
        String lang = lang(p);
        for (var e : bars.entrySet()) if (!e.getKey().equals(lang)) e.getValue().removePlayer(p);
        bars.computeIfAbsent(lang, k -> new ServerBossEvent(Component.literal(title(k)), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.NOTCHED_10)).addPlayer(p);
    }

    /** The boss bar as the player sees it, or null when they have none. */
    static Component barName(ServerPlayer p) {
        for (ServerBossEvent b : bars.values()) if (b.getPlayers().contains(p)) return b.getName();
        return null;
    }

    private static boolean finaleWarned;

    private static void bars() {
        // five minutes before the finale everybody hears it, also those deep in a puzzle
        if (hunt.phase() == Hunt.Phase.SPREAD && hunt.rules().finaleAt() > 0 && !paused) {
            long left = hunt.rules().finaleAt() * 60_000L - clock;
            if (left > 5 * 60_000L) finaleWarned = false;
            else if (!finaleWarned && left > 0) {
                finaleWarned = true;
                everybody(p -> p.sendSystemMessage(line(Text.t("event.finale.soon", "In 5 Minuten beginnt das Finale. Wer gerade an einer Station ist, löst sie noch zu Ende, dann fahren alle Züge zur Lobby."))));
            }
        }
        for (var e : bars.entrySet()) {
            String lang = e.getKey();
            ServerBossEvent b = e.getValue();
            int finaleAt = hunt.rules().finaleAt() > 0 ? hunt.rules().finaleAt() : hunt.rules().minutes();
            long minutes = clock / 60_000;
            MutableComponent name = Component.literal(title(lang) + ": ").withStyle(ChatFormatting.AQUA);
            float progress = 0;
            if (paused) {
                name.append(Text.t("event.bar.pause", "kurze Pause").withStyle(ChatFormatting.WHITE));
            } else switch (hunt.phase()) {
                case ARRIVE -> name.append(Text.t("event.bar.arrive", "gleich geht es los").withStyle(ChatFormatting.WHITE));
                case SPREAD -> {
                    long left = Math.max(0, finaleAt - minutes);
                    name.append((left == 1 ? Text.t("event.bar.spread1", "unterwegs, Finale in 1 Minute") : Text.t("event.bar.spread", "unterwegs, Finale in %s Minuten", left))
                            .withStyle(ChatFormatting.WHITE));
                    progress = Math.min(1f, clock / (finaleAt * 60_000f));
                }
                case FINALE -> {
                    int all = 0, there = 0;
                    for (Runner r : hunt.runners()) {
                        // a piece at the treasure stays there when its player leaves
                        if (!r.online() && !r.delivered()) continue;
                        all++;
                        if (r.delivered()) there++;
                    }
                    name.append(Text.t("event.bar.finale", "Finale, %s von %s Stücken beim Schatz", there, all).withStyle(ChatFormatting.WHITE));
                    // the evening's end opens it anyway (Hunt.tick): how long still
                    int end = hunt.rules().minutes();
                    if (end > hunt.rules().finaleAt()) {
                        long left = Math.max(0, end - minutes);
                        name.append(Text.t(left == 1 ? "event.bar.finale.left1" : "event.bar.finale.left", left == 1 ? ", noch 1 Minute" : ", noch %s Minuten", left)
                                .withStyle(ChatFormatting.WHITE));
                    }
                    progress = all == 0 ? 0 : there / (float) all;
                }
                case DONE -> {
                    name.append(Text.t("event.bar.done", "der Schatz ist offen").withStyle(ChatFormatting.GOLD));
                    progress = 1;
                }
            }
            b.setName(name);
            b.setProgress(Math.max(0, Math.min(1, progress)));
            b.setColor(hunt.phase() == Hunt.Phase.FINALE || hunt.phase() == Hunt.Phase.DONE ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.WHITE);
        }
    }

    // ---- what comes from a game ----

    static void act(ServerPlayer p, EventNet.Act a) {
        if (hunt == null || stopped) return;
        if (a.what() == EventNet.Act.ANSWER) answer(p, a.text());
        else if (a.what() == EventNet.Act.HINT) hint(p);
        else if (a.what() == EventNet.Act.CHECK) check(p);
        else if (a.what() == EventNet.Act.SKIP) skip(p);
    }

    /** Who is at a riddle right now: the stations and the players, for the command that ends one. */
    static List<String> atRiddles() {
        List<String> out = new ArrayList<>();
        if (hunt != null) for (Hunt.Place p : hunt.places()) {
            if (hunt.playing(p.def.id()) == null) continue;
            out.add(p.def.id());
            for (Runner r : p.meeting().members()) out.add(r.name);
        }
        return out;
    }

    /** An admin ends the riddle at a station, or the one a player is at, as solved; returns why not, or null. */
    static String solveNow(String who) {
        Runner r = hunt.byName(who);
        String station = r != null && r.meeting() != null ? r.meeting().place().def.id() : who;
        if (!hunt.solveNow(station, clock)) return "Bei " + who + " wird gerade kein Rätsel gespielt. Am Rätsel: " + String.join(", ", atRiddles());
        notesNow();
        return null;
    }

    /** When a station's group last asked whether it is right: not a way to try everything through. */
    private static final Map<String, Long> checked = new HashMap<>();

    /** "Fertig": the box is looked at right now, and the player hears what is missing. */
    public static void check(ServerPlayer p) {
        if (hunt == null || stopped || paused) return;
        Runner r = hunt.runner(p.getUUID().toString());
        Hunt.Meeting m = r == null ? null : r.meeting();
        if (m == null || !m.together()) {
            p.sendSystemMessage(Text.t("event.answer.none", "Gerade gibt es nichts zu lösen.").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (m.riddle().type() == EventData.Type.ANSWER) {
            p.sendSystemMessage(Text.t("event.answer.how", "Eure Antwort: %s oder im Buch.", command("/jagd antwort ", "/jagd antwort ...")).withStyle(ChatFormatting.GRAY));
        } else if (m.riddle().type() == EventData.Type.CONDITIONS) {
            Long last = checked.get(m.place().def.id());
            long now = System.currentTimeMillis();
            if (last != null && now - last < 5000) {
                p.sendSystemMessage(Text.t("event.check.wait", "Einen Moment, gleich kannst du wieder prüfen lassen.").withStyle(ChatFormatting.GRAY));
                return;
            }
            checked.put(m.place().def.id(), now);
            int[] n = EventPuzzles.checkNow(server, hunt, m, clock);
            if (n[0] < n[1]) {
                p.sendSystemMessage(line(m.riddle().extra().progress() ? Text.t("event.check.part", "Noch nicht ganz: %s von %s sind geschafft.", n[0], n[1])
                        : Text.t("event.check.no", "Noch nicht ganz. Vergleicht noch einmal genau.")));
            }
        } else {
            p.sendSystemMessage(line(Text.t("event.check.no", "Noch nicht ganz. Vergleicht noch einmal genau.")));
        }
        long skip = r.meeting() == m ? hunt.skipIn(m, clock) : -1;
        if (skip == 0) p.sendSystemMessage(line(Text.t("event.skip.ready", "Hängt ihr fest? Ihr könnt auch ohne Lösung weiterfahren: %s",
                button("/jagd weiter", Text.t("event.skip.button", "[Weiterfahren]")))));
        notesNow();
    }

    /** "Weiterfahren": on without the solution, once everybody of the group says so. */
    public static void skip(ServerPlayer p) {
        if (hunt == null || stopped || paused) return;
        Runner r = hunt.runner(p.getUUID().toString());
        Hunt.Meeting m = r == null ? null : r.meeting();
        switch (hunt.skip(p.getUUID().toString(), clock)) {
            case NO_STATION -> p.sendSystemMessage(Text.t("event.answer.none", "Gerade gibt es nichts zu lösen.").withStyle(ChatFormatting.GRAY));
            case TOO_EARLY -> {
                long in = hunt.skipIn(m, clock);
                p.sendSystemMessage((in < 0 ? Text.t("event.skip.never", "Ohne Lösung geht es heute nicht weiter.")
                        : Text.t("event.skip.early", "Weiterfahren ohne Lösung geht in %s.", in / 60 + ":" + String.format(Locale.ROOT, "%02d", in % 60))).withStyle(ChatFormatting.GRAY));
            }
            case WAITING -> p.sendSystemMessage(line(Text.t("event.skip.waiting", "Verstanden. Sobald %s auch weiterfahren möchte, geht die Tür auf.", names(hunt.partners(r)))));
            case DONE -> {
            }
        }
        notesNow();
    }

    public static void answer(ServerPlayer p, String text) {
        if (hunt == null || stopped || paused) return;
        Hunt.Answer res = hunt.answer(p.getUUID().toString(), text.strip(), clock);
        switch (res) {
            case NO_STATION -> p.sendSystemMessage(Text.t("event.answer.none", "Gerade gibt es nichts zu lösen.").withStyle(ChatFormatting.GRAY));
            case NOT_TOGETHER -> p.sendSystemMessage(Text.t("event.answer.wait", "Wartet, bis ihr beide an der Station seid.").withStyle(ChatFormatting.GRAY));
            case COOLDOWN -> p.sendSystemMessage(Text.t("event.answer.cooldown", "Kurz durchatmen: nach einer falschen Antwort zählt die nächste erst nach ein paar Sekunden.").withStyle(ChatFormatting.GRAY));
            case NOT_IN_BOOK -> p.sendSystemMessage(Text.t("event.answer.here", "Dieses Rätsel löst ihr in der Station, nicht im Buch.").withStyle(ChatFormatting.GRAY));
            default -> {
            }
        }
        notesNow();
    }

    public static void hint(ServerPlayer p) {
        if (hunt == null || stopped) return;
        if (!hunt.hint(p.getUUID().toString())) {
            p.sendSystemMessage(Text.t("event.hint.notyet", "Der Tipp kommt nach %s Minuten an der Station.", hunt.rules().hintAfter() / 60).withStyle(ChatFormatting.GRAY));
        } else {
            Runner r = hunt.runner(p.getUUID().toString());
            if (r != null && r.meeting() != null && r.meeting().hintsTaken() >= r.meeting().hintsReady() && r.meeting().hintsReady() < Math.min(2, r.meeting().riddle().hints().size())) {
                p.sendSystemMessage(Text.t("event.hint2.notyet", "Der nächste Tipp kommt etwas später.").withStyle(ChatFormatting.GRAY));
            }
        }
        notesNow();
    }

    // ---- small things ----

    static String lang(ServerPlayer p) {
        return Texts.lang(p.clientInformation().language());
    }

    static String title(String lang) {
        String t = hunt == null ? "" : Texts.pick(hunt.rules().title(), lang);
        return t.isEmpty() ? "Winterjagd" : t;
    }

    private static MutableComponent line(Component c) {
        return Component.literal("» ").withStyle(ChatFormatting.AQUA).append(c.copy().withStyle(ChatFormatting.WHITE));
    }

    private static MutableComponent gold(String s) {
        return Component.literal(s).withStyle(ChatFormatting.GOLD);
    }

    private static MutableComponent names(List<Runner> rs) {
        MutableComponent c = Component.empty();
        for (int i = 0; i < rs.size(); i++) {
            if (i > 0) c.append(Text.t(i == rs.size() - 1 ? "event.and" : "event.comma", i == rs.size() - 1 ? " und " : ", "));
            c.append(gold(rs.get(i).name));
        }
        return c;
    }

    private static MutableComponent button(String command, MutableComponent label) {
        return label.withStyle(s -> s.withColor(ChatFormatting.GREEN).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal(command))));
    }

    private static MutableComponent command(String suggest, String shown) {
        return Component.literal(shown).withStyle(s -> s.withColor(ChatFormatting.GOLD).withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, suggest)));
    }

    /** The event's title letters (Young Serif, SIL Open Font License, in Core's assets); a game without them draws the usual ones. */
    private static final net.minecraft.resources.ResourceLocation TITLE_FONT = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "title"),
            SUBTITLE_FONT = net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "subtitle");

    private static void title(ServerPlayer p, Component title, Component sub) {
        // titles are short (a word or two, subtitles under 30 letters): the game draws them at a fixed size over everything
        p.connection.send(new ClientboundSetTitlesAnimationPacket(5, 40, 10));
        p.connection.send(new ClientboundSetSubtitleTextPacket(sub.copy().withStyle(st -> st.withFont(SUBTITLE_FONT))));
        p.connection.send(new ClientboundSetTitleTextPacket(title.copy().withStyle(ChatFormatting.AQUA).withStyle(st -> st.withFont(TITLE_FONT))));
    }

    private static void sound(ServerPlayer p, net.minecraft.sounds.SoundEvent s, float pitch) {
        sound(p, s, 0.5f, pitch);
    }

    /** A cue for this player alone; the loud ones (toast, level up, bell, beacon) are given less. */
    private static void sound(ServerPlayer p, net.minecraft.sounds.SoundEvent s, float volume, float pitch) {
        p.playNotifySound(s, SoundSource.MASTER, volume, pitch);
    }

    private static void everybody(java.util.function.Consumer<ServerPlayer> f) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Runner r = hunt.runner(p.getUUID().toString());
            if (r != null && r.online()) f.accept(p);
        }
    }

    private static void command(String c) {
        try {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), c);
        } catch (RuntimeException e) {
            KronwerkeCore.LOGGER.warn("event: the command '{}' failed: {}", c, e.toString());
        }
    }
}
