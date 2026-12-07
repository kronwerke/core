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
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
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
 * where the players are, once a second, and what it says turned into lines, titles, sounds,
 * the boss bar and what each game shows. It is there when the server has kronwerke/event/
 * with an event.json; without it nothing of this runs. What was done so far is written to
 * kronwerke/event/state.json every half minute, so a restart in the middle of the evening
 * loses nobody's contacts.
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

    /** What the server keeps for a player beside the machine: whether they moved lately, and what the book shows of the last station. */
    private static final class Track {
        double x, y, z;
        float yaw, pitch;
        long moved = System.currentTimeMillis();
        boolean dirty = true;
        String lastView = "";
        String last = "", lastKind = "", wrong = "", found = "";
        int soloShown;
    }

    private EventMode() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(EventNet::register);
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> start(e.getServer()));
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (ServerStoppingEvent e) -> stopping());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (hunt != null && e.getServer().getTickCount() % 20 == 0) second();
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) joined(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) left(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangeGameModeEvent e) -> {
            if (hunt != null && e.getEntity() instanceof ServerPlayer p && server != null) server.execute(() -> modeChanged(p));
        });
    }

    // ---- what the commands see ----

    public static boolean on() {
        return hunt != null;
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

    /** What a player does in the hunt, for the bench: the state's name, or empty for somebody not in it. */
    public static String stateOf(UUID id) {
        if (hunt == null) return "";
        Runner r = hunt.runner(id.toString());
        return r == null ? "" : hunt.state(r).name().toLowerCase(Locale.ROOT);
    }

    // ---- the evening ----

    private static void start(MinecraftServer s) {
        server = s;
        if (!Files.isRegularFile(DIR.resolve("event.json"))) return;
        EventData data = EventData.read(DIR);
        for (String p : data.problems()) KronwerkeCore.LOGGER.warn("event: {}", p);
        hunt = new Hunt(data, System.nanoTime());
        hunt.ground = EventMode::ground;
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
        KronwerkeCore.LOGGER.info("event: {} stations, {} snippet spots, {} problems", data.stations().size(), data.spots().size(), data.problems().size());
        if (!stopped && data.rules().bench()) EventBench.start(s, phaseName());
    }

    private static void stopping() {
        if (hunt == null) return;
        // first of everything that hears of the stop: spark still runs and can save the profile
        save();
        EventBench.stop(true);
        for (ServerBossEvent b : bars.values()) b.removeAllPlayers();
        bars.clear();
        hunt = null;
        tracks.clear();
        server = null;
    }

    /** Reads the files again: the stations, the riddles and the rules change while the evening runs. */
    public static List<String> reload() {
        EventData data = EventData.read(DIR);
        for (String p : data.problems()) KronwerkeCore.LOGGER.warn("event: {}", p);
        if (hunt == null) {
            if (server != null && Files.isRegularFile(DIR.resolve("event.json"))) {
                start(server);
                for (ServerPlayer p : server.getPlayerList().getPlayers()) joined(p);
            }
            return data.problems();
        }
        hunt.setData(data);
        tracks.values().forEach(t -> t.dirty = true);
        return data.problems();
    }

    public static void begin() {
        if (hunt == null || hunt.phase() != Hunt.Phase.ARRIVE) return;
        stopped = false;
        paused = false;
        clock = 0;
        lastReal = System.currentTimeMillis();
        hunt.start(clock);
        for (String c : hunt.rules().onStart()) command(c);
        EventBench.phase("spread");
        everybody(p -> title(p, Text.t("event.title.start", "Los geht's!"), Text.t("event.title.start.sub", "Folge deiner Spur")));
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
        if (seen == Hunt.Phase.DONE) opened();
    }

    public static void stop() {
        if (hunt == null) return;
        stopped = true;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) takeBack(p, true);
        for (ServerBossEvent b : bars.values()) b.removeAllPlayers();
        bars.clear();
        dirtyAll();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sendView(p);
        EventBench.stop(false);
        save();
    }

    public static void reset() {
        if (hunt == null) return;
        hunt.reset(clock);
        clock = 0;
        paused = false;
        boolean wasStopped = stopped;
        stopped = false;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            takeBack(p, true);
            tracks.remove(p.getUUID());
            if (participant(p)) joined(p);
        }
        if (wasStopped && hunt.rules().bench()) EventBench.start(server, phaseName());
        else EventBench.phase("arrive");
        save();
    }

    public static void save() {
        if (hunt == null) return;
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
        if (p instanceof de.kronwerke.core.loadtest.LoadBot) return EventBots.is(p);
        if (de.kronwerke.core.camera.Camera.is(p) || p.isSpectator()) return false;
        if (hunt != null) for (String n : hunt.rules().exclude()) if (n.equalsIgnoreCase(p.getGameProfile().getName())) return false;
        return true;
    }

    static Pos pos(ServerPlayer p) {
        return new Pos(p.level().dimension().location().toString(), p.getX(), p.getY(), p.getZ());
    }

    static void joined(ServerPlayer p) {
        if (hunt == null || stopped || !participant(p)) return;
        hunt.join(p.getUUID().toString(), p.getGameProfile().getName(), pos(p), clock);
        Track t = tracks.computeIfAbsent(p.getUUID(), k -> new Track());
        t.dirty = true;
        t.lastView = "";
        bar(p);
        if (hunt.phase() == Hunt.Phase.ARRIVE) {
            p.sendSystemMessage(line(Text.t("event.welcome", "Willkommen zur %s! Gleich geht es los. Du triffst heute viele Leute, immer zu zweit. Mit %s öffnest du dein Buch.",
                    title(lang(p)), Component.keybind("key.kronwerke.journal").withStyle(ChatFormatting.GOLD))));
        }
        notes();
    }

    private static void left(ServerPlayer p) {
        if (hunt == null) return;
        Runner r = hunt.runner(p.getUUID().toString());
        if (r == null) return;
        hunt.leave(r.id, clock);
        takeBack(p, true);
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

    // ---- once a second ----

    private static void second() {
        if (stopped) return;
        long real = System.currentTimeMillis();
        if (!paused && hunt.phase() != Hunt.Phase.ARRIVE && hunt.phase() != Hunt.Phase.DONE) clock += Math.min(5000, real - lastReal);
        lastReal = real;
        long afk = hunt.rules().afkAfter() * 1000L;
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
        }
        if (!paused) hunt.tick(clock);
        // the lines of this second first, then what a new phase brings (the treasure opening)
        notes();
        phaseChanged();
        bars();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            Runner r = hunt.runner(p.getUUID().toString());
            if (r == null || !r.online()) continue;
            marks(p, r);
            Track t = tracks.get(p.getUUID());
            if (t != null && (t.dirty || server.getTickCount() % 200 == 0)) sendView(p);
            if (r.solo() != null) trace(p, r);
        }
        EventBots.second(hunt, clock);
        if (server.getTickCount() % 600 == 0) save();
    }

    // ---- what the machine says, said to the players ----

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
        switch (n.kind()) {
            case PAIRED, TRIO -> {
                takeBack(p, false);
                t.wrong = "";
                MutableComponent who = names(hunt.partners(r));
                p.sendSystemMessage(line(Text.t(n.kind() == Kind.TRIO ? "event.trio" : "event.paired",
                        n.kind() == Kind.TRIO ? "Neue Spur! Du stößt zu %s, ihr seid zu dritt." : "Neue Spur! Dein Partner: %s.", who)));
                p.sendSystemMessage(clueLine(Component.literal(clue(r, lang))));
                sound(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 1.2f);
            }
            case TRIO_JOINED -> p.sendSystemMessage(line(Text.t("event.trio.joined", "%s kommt dazu, ihr seid zu dritt.", gold(n.text()))));
            case ARRIVED -> {
                p.sendSystemMessage(line(Text.t("event.arrived", "Du bist da! %s ist noch unterwegs.", names(hunt.partners(r)))));
                sound(p, SoundEvents.NOTE_BLOCK_BELL.value(), 1.0f);
            }
            case TOGETHER -> {
                give(p, r);
                // a subtitle wider than the screen is cut at both sides: a trio's two names go to the chat line below instead
                List<Runner> ps = hunt.partners(r);
                title(p, Text.t("event.title.together", "Gefunden!"), ps.size() == 1 ? gold(ps.get(0).name) : Text.t("event.title.trio", "Ihr seid zu dritt"));
                p.sendSystemMessage(line(Text.t("event.together", "Ihr seid vollzählig. Nur du siehst deinen Teil des Rätsels, erzählt euch, was ihr habt:")));
                p.sendSystemMessage(Component.literal("  " + piece(r, lang)).withStyle(ChatFormatting.WHITE));
                p.sendSystemMessage(Text.t("event.answer.how", "Eure Antwort: %s oder im Buch.", command("/jagd antwort ", "/jagd antwort ...")).withStyle(ChatFormatting.GRAY));
                sound(p, SoundEvents.PLAYER_LEVELUP, 1.4f);
            }
            case HINT_READY -> p.sendSystemMessage(line(Text.t("event.hint.ready", "Knifflig? Ein Tipp liegt bereit: %s", button("/jagd tipp",
                    Text.t("event.hint.button", "[Tipp zeigen]")))));
            case HINT -> {
                if (m != null) p.sendSystemMessage(line(Text.t("event.hint", "Tipp: %s", Component.literal(Texts.pick(m.riddle().hint(), lang)).withStyle(ChatFormatting.WHITE))));
            }
            case WRONG -> {
                t.wrong = n.text();
                p.sendSystemMessage(Text.t("event.wrong", "%s, leider nicht. Versucht es weiter!", Component.literal(n.text()).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
                sound(p, SoundEvents.NOTE_BLOCK_BASS.value(), 0.8f);
            }
            case SOLVED, SOLUTION -> {
                takeBack(p, false);
                t.lastKind = n.kind() == Kind.SOLVED ? "solved" : "solution";
                t.last = solution(n.text(), lang);
                t.wrong = "";
                if (n.kind() == Kind.SOLVED) {
                    title(p, Text.t("event.title.solved", "Gelöst!"), Text.t("event.contacts", "Kontakte: %s", r.contacts()));
                    sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f);
                } else {
                    p.sendSystemMessage(line(Text.t("event.solution", "Die Zeit ist um. Die Lösung war: %s. Das zählt trotzdem!", gold(t.last))));
                }
            }
            case PARTNER_LOST -> p.sendSystemMessage(line(Text.t("event.partner.lost", "Dein Partner schafft es gerade nicht. Bleib hier, ich schicke dir jemand anderen.")));
            case PARTNER_NEW -> p.sendSystemMessage(line(Text.t("event.partner.new", "%s ist auf dem Weg zu dir.", gold(n.text()))));
            case TOO_LATE -> {
                takeBack(p, false);
                p.sendSystemMessage(line(Text.t("event.too.late", "Das hat zu lange gedauert, dein Partner macht schon weiter. Du bekommst gleich eine neue Spur.")));
            }
            case SOLO -> {
                t.found = "";
                p.sendSystemMessage(line(Text.t("event.solo", "Gerade ist niemand frei. Ganz in der Nähe liegt etwas versteckt, such es! Die Ecke oben rechts sagt dir, ob es warm oder kalt ist.")));
                sound(p, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f);
            }
            case SOLO_DONE -> {
                t.found = foundText(n.text(), lang);
                String reward = hunt.rules().soloReward();
                if (!reward.isEmpty()) {
                    ItemStack s = ItemSpecs.stack(reward);
                    if (s != null && !p.getInventory().add(s)) p.drop(s, false);
                }
                p.sendSystemMessage(line(Text.t("event.solo.done", "Gefunden! %s", Component.literal(t.found).withStyle(ChatFormatting.WHITE))));
                sound(p, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2f);
            }
            case SOLO_OVER -> {
            }
            case LOOKING -> p.sendSystemMessage(Text.t("event.looking", "Gleich geht es weiter, ich suche dir einen Partner.").withStyle(ChatFormatting.GRAY));
            case FINALE -> {
                takeBack(p, false);
                givePiece(p, r, lang);
                title(p, Text.t("event.title.finale", "Finale"), Text.t("event.title.finale.sub", "Alle Spuren führen zum Schatz"));
                p.sendSystemMessage(line(Text.t("event.finale", "Alle Spuren führen jetzt zum Schatz. Dein letztes Stück: %s", gold(word(r, lang)))));
                p.sendSystemMessage(clueLine(Component.literal(clue(r, lang))));
                sound(p, SoundEvents.BEACON_ACTIVATE, 1.0f);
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
            sound(p, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f);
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

    /** The place riddle that leads the player where they are going. */
    static String clue(Runner r, String lang) {
        if (r.finale()) {
            List<JsonElement> cs = hunt.data().treasure().clues();
            if (cs.isEmpty()) return lang.equals("de") ? "Komm zum Schatz." : "Come to the treasure.";
            return Texts.pick(cs.get(Math.abs(r.id.hashCode()) % cs.size()), lang);
        }
        Hunt.Meeting m = r.meeting();
        if (m == null) return "";
        List<JsonElement> cs = m.place().def.clues();
        return cs.isEmpty() ? "" : Texts.pick(cs.get(m.clue(r.id) % cs.size()), lang);
    }

    /** The player's piece of the riddle: theirs alone. With three at a riddle of two pieces, the third shares the first's. */
    static String piece(Runner r, String lang) {
        Hunt.Meeting m = r.meeting();
        if (m == null || !m.together()) return "";
        List<EventData.Piece> ps = m.riddle().pieces();
        int role = m.role(r.id);
        return Texts.pick(ps.get(role < ps.size() ? role : role % ps.size()).text(), lang);
    }

    private static EventData.Piece pieceDef(Runner r) {
        Hunt.Meeting m = r.meeting();
        if (m == null) return null;
        List<EventData.Piece> ps = m.riddle().pieces();
        int role = m.role(r.id);
        return ps.get(role < ps.size() ? role : role % ps.size());
    }

    /** The solution of a riddle named "station#index", for the book and the line. */
    private static String solution(String which, String lang) {
        int hash = which.lastIndexOf('#');
        Hunt.Place place = hash < 0 ? null : hunt.place(which.substring(0, hash));
        if (place == null) return "";
        int i = Integer.parseInt(which.substring(hash + 1));
        if (i >= place.def.riddles().size()) return "";
        EventData.Riddle rd = place.def.riddles().get(i);
        String s = Texts.pick(rd.solution(), lang);
        return s.isEmpty() && !rd.answers().isEmpty() ? rd.answers().get(0) : s;
    }

    /** What a found spot says: its snippet from the data, or a word for a spot that was made up. */
    private static String foundText(String spot, String lang) {
        for (EventData.Spot s : hunt.data().spots()) if (s.id().equals(spot)) return Texts.pick(s.text(), lang);
        // the server has no language files: the line is picked here, like the data's texts
        return lang.equals("de") ? "Nur ein paar Spuren im Schnee. Aber gut gesucht!" : "Just a few tracks in the snow. But well searched!";
    }

    // ---- items ----

    private static ItemStack marked(ItemStack s, Component name) {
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
        marked(s, w.isEmpty() ? Text.t("event.piece.name", "Letztes Stück") : Text.t("event.piece.name", "Letztes Stück").append(": " + w));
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

    private static void dirtyAll() {
        tracks.values().forEach(t -> t.dirty = true);
    }

    static JsonObject view(ServerPlayer p) {
        JsonObject o = new JsonObject();
        Runner r = hunt == null ? null : hunt.runner(p.getUUID().toString());
        if (hunt == null || stopped || r == null || !r.online()) {
            o.addProperty("on", false);
            return o;
        }
        String lang = lang(p);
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
        o.addProperty("clue", clue(r, lang));
        if (m != null) {
            if (m.arrived(r.id)) o.addProperty("station", Texts.pick(m.place().def.name(), lang));
            o.addProperty("piece", piece(r, lang));
            EventData.Piece pd = m.together() ? pieceDef(r) : null;
            if (pd != null && !pd.give().isEmpty()) o.addProperty("piece_item", pd.give());
            o.addProperty("hint_ready", m.hintReady());
            if (m.hintTaken()) o.addProperty("hint", Texts.pick(m.riddle().hint(), lang));
            if (m.together()) {
                long left = hunt.rules().solutionAfter() * 1000L - (clock - m.togetherSince());
                o.addProperty("solution_in", Math.max(0, left / 1000));
                long hint = hunt.rules().hintAfter() * 1000L - (clock - m.togetherSince());
                o.addProperty("hint_in", Math.max(0, hint / 1000));
            }
        }
        o.addProperty("wrong", t.wrong);
        o.addProperty("last", t.last);
        o.addProperty("last_kind", t.lastKind);
        if (r.solo() != null) o.addProperty("solo", true);
        o.addProperty("found", t.found);
        if (r.finale()) {
            o.addProperty("word", word(r, lang));
            o.addProperty("missing", hunt.missing().size());
        }
        if (hunt.phase() == Hunt.Phase.DONE) {
            o.addProperty("open", true);
            o.addProperty("sentence", sentence(lang));
            o.addProperty("opened", Texts.pick(hunt.data().treasure().opened(), lang));
        }
        // the arrow can wait a while, so the riddle is read first
        boolean arrow = st == State.FINALE || (m != null && clock - m.joinedAt(r.id) >= hunt.rules().arrowAfter() * 1000L);
        o.addProperty("arrow", arrow);
        if (m != null && !arrow) o.addProperty("arrow_in", (hunt.rules().arrowAfter() * 1000L - (clock - m.joinedAt(r.id))) / 1000);
        return o;
    }

    static void sendView(ServerPlayer p) {
        Track t = tracks.computeIfAbsent(p.getUUID(), k -> new Track());
        t.dirty = false;
        if (!p.connection.hasChannel(EventNet.View.TYPE)) return;
        JsonObject v = view(p);
        String s = v.toString();
        if (s.equals(t.lastView)) return;
        t.lastView = s;
        PacketDistributor.sendToPlayer(p, new EventNet.View(VillageNet.pack(v)));
    }

    /** Opens the book in the player's game. */
    public static void openBook(ServerPlayer p) {
        JsonObject v = view(p);
        v.addProperty("open_book", System.nanoTime());
        if (p.connection.hasChannel(EventNet.View.TYPE)) PacketDistributor.sendToPlayer(p, new EventNet.View(VillageNet.pack(v)));
    }

    private static void marks(ServerPlayer p, Runner r) {
        if (!p.connection.hasChannel(EventNet.Marks.TYPE)) return;
        Pos target = hunt.target(r);
        // no arrow before its time: the place riddle is read first
        Hunt.Meeting m = r.meeting();
        if (m != null && !m.together() && clock - m.joinedAt(r.id) < hunt.rules().arrowAfter() * 1000L) target = null;
        int heat = 0;
        if (r.solo() != null && target != null) {
            double d = pos(p).distance(target);
            heat = d < 6 ? 5 : d < 12 ? 4 : d < 20 ? 3 : d < 30 ? 2 : 1;
            target = null;
        }
        List<EventNet.Mark> ps = new ArrayList<>();
        for (Runner x : hunt.partners(r)) {
            if (x.pos() != null && x.online()) ps.add(new EventNet.Mark(x.name, x.pos().dim(), x.pos().x(), x.pos().y(), x.pos().z()));
        }
        PacketDistributor.sendToPlayer(p, target == null ? new EventNet.Marks("", 0, 0, 0, heat, ps)
                : new EventNet.Marks(target.dim(), target.x(), target.y(), target.z(), heat, ps));
    }

    /** A little whirl of snow over the spot of the player's task, which only they see, once they are near. */
    private static void trace(ServerPlayer p, Runner r) {
        Pos s = r.solo().pos();
        if (!s.dim().equals(p.level().dimension().location().toString()) || pos(p).distance(s) > 10) return;
        p.serverLevel().sendParticles(p, ParticleTypes.SNOWFLAKE, true, s.x(), s.y() + 0.6, s.z(), 8, 0.25, 0.4, 0.25, 0.01);
        p.serverLevel().sendParticles(p, ParticleTypes.END_ROD, true, s.x(), s.y() + 0.3, s.z(), 1, 0.1, 0.1, 0.1, 0.0);
    }

    /** A made-up spot on the ground, where the chunk is loaded; null where it is not, so none is made there. */
    private static Pos ground(Pos p) {
        if (server == null) return p;
        ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, ResourceLocation.parse(p.dim())));
        if (level == null) return null;
        int x = net.minecraft.util.Mth.floor(p.x()), z = net.minecraft.util.Mth.floor(p.z());
        LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
        if (chunk == null || level.dimensionType().hasCeiling()) return null;
        int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15) + 1;
        // not on water: a snippet is looked for on foot
        if (!level.getFluidState(new net.minecraft.core.BlockPos(x, y - 1, z)).isEmpty()) return null;
        return new Pos(p.dim(), x + 0.5, y, z + 0.5);
    }

    // ---- the boss bar ----

    private static void bar(ServerPlayer p) {
        String lang = lang(p);
        for (var e : bars.entrySet()) if (!e.getKey().equals(lang)) e.getValue().removePlayer(p);
        bars.computeIfAbsent(lang, k -> new ServerBossEvent(Component.literal(title(k)), BossEvent.BossBarColor.WHITE, BossEvent.BossBarOverlay.NOTCHED_10)).addPlayer(p);
    }

    private static void bars() {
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
                    name.append(Text.t("event.bar.spread", "unterwegs, Finale in %s Minuten", left).withStyle(ChatFormatting.WHITE));
                    progress = Math.min(1f, clock / (finaleAt * 60_000f));
                }
                case FINALE -> {
                    int all = 0, there = 0;
                    for (Runner r : hunt.runners()) {
                        if (!r.online()) continue;
                        all++;
                        if (r.delivered()) there++;
                    }
                    name.append(Text.t("event.bar.finale", "Finale, %s von %s Stücken beim Schatz", there, all).withStyle(ChatFormatting.WHITE));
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
    }

    public static void answer(ServerPlayer p, String text) {
        if (hunt == null || stopped || paused) return;
        Hunt.Answer res = hunt.answer(p.getUUID().toString(), text.strip(), clock);
        switch (res) {
            case NO_STATION -> p.sendSystemMessage(Text.t("event.answer.none", "Gerade gibt es nichts zu lösen.").withStyle(ChatFormatting.GRAY));
            case NOT_TOGETHER -> p.sendSystemMessage(Text.t("event.answer.wait", "Wartet, bis ihr beide an der Station seid.").withStyle(ChatFormatting.GRAY));
            default -> {
            }
        }
        notes();
    }

    public static void hint(ServerPlayer p) {
        if (hunt == null || stopped) return;
        if (!hunt.hint(p.getUUID().toString())) {
            p.sendSystemMessage(Text.t("event.hint.notyet", "Der Tipp kommt nach %s Minuten an der Station.", hunt.rules().hintAfter() / 60).withStyle(ChatFormatting.GRAY));
        }
        notes();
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

    private static MutableComponent clueLine(Component c) {
        return Component.literal("  ").append(c.copy().withStyle(ChatFormatting.ITALIC, ChatFormatting.YELLOW)).append(" ")
                .append(button("/jagd buch", Text.t("event.book.button", "[Buch]")));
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

    private static void title(ServerPlayer p, Component title, Component sub) {
        // titles are short (a word or two, subtitles under 30 letters): the game draws them at a fixed size over everything
        p.connection.send(new ClientboundSetTitlesAnimationPacket(5, 40, 10));
        p.connection.send(new ClientboundSetSubtitleTextPacket(sub));
        p.connection.send(new ClientboundSetTitleTextPacket(title.copy().withStyle(ChatFormatting.AQUA)));
    }

    private static void sound(ServerPlayer p, net.minecraft.sounds.SoundEvent s, float pitch) {
        p.playNotifySound(s, SoundSource.MASTER, 0.7f, pitch);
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
