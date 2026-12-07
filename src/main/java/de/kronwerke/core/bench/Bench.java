package de.kronwerke.core.bench;

import com.sun.management.GarbageCollectionNotificationInfo;
import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.config.KronwerkeConfig;
import de.kronwerke.core.loadtest.LoadBot;
import de.kronwerke.core.mixin.BenchChunkMapAccessor;
import de.kronwerke.core.mixin.BenchDistanceAccessor;
import de.kronwerke.core.mixin.BenchLevelAccessor;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.SharedConstants;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

import javax.management.NotificationEmitter;
import javax.management.openmbean.CompositeData;
import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.lang.management.ThreadMXBean;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.regex.Pattern;

/**
 * The benchmark recorder (/kw bench). Once a second it writes one line to
 * kronwerke/bench/NAME.jsonl with what explains the tick time of that second: the time of
 * every tick, memory and garbage collection, per dimension the chunks and entities that tick,
 * and per player where it is, how fast it moves, how many of the chunks it keeps ticking and
 * sees no other player shares, the mobs around it and what was sent to it. Players appear
 * under a hash; NAME.players.tsv next to it says whose hash is whose and is not meant to
 * leave the server. docs/BENCH.md describes the lines.
 *
 * Gathering runs on the server thread at the end of the tick that closes a second; what that
 * cost is written into the line itself ("self"), so it can be told apart. Building the line
 * and writing it is left to a thread of its own.
 */
public final class Bench {
    /** True while recording; the mixins count only then. */
    public static volatile boolean on;
    /** Set for the tick before a sample: the chunk tick mixin notes which chunks tick in it. */
    public static boolean collect;

    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9._-]{1,64}");
    private static final long SECOND = 1_000_000_000L;
    private static final ThreadMXBean THREADS = ManagementFactory.getThreadMXBean();
    private static final ConcurrentLinkedQueue<Sample.Gc> GCS = new ConcurrentLinkedQueue<>();
    private static volatile long liveAfterGc = -1;
    private static boolean gcListening;

    private static MinecraftServer server;
    private static String name;
    private static BenchWriter writer;
    private static BenchSpark spark;
    private static String phase;
    private static long startNanos, startEpoch;
    private static long tickStart, windowStart;
    private static long[] ticks = new long[64];
    private static int tickCount;
    private static Sample pending;
    private static long lastServerCpu = -1, lastProcessCpu = -1;
    private static int lines;
    private static double selfTotalMs, selfMaxMs;
    private static long tickedNanosTotal;
    private static int tickedTotal;
    private static byte[] salt;
    private static final Map<UUID, String> HASHES = new HashMap<>();
    private static final Map<UUID, Last> LAST = new HashMap<>();

    private record Last(double x, double y, double z, String dim, long nanos) {
    }
    private static final Map<UUID, ByteCounter> BYTES = new HashMap<>();

    private Bench() {
    }

    public static boolean running() {
        return on;
    }

    public static String name() {
        return name;
    }

    static Path dir() {
        return FMLPaths.GAMEDIR.get().resolve("kronwerke").resolve("bench");
    }

    public static boolean validName(String n) {
        return NAME.matcher(n).matches();
    }

    /** Starts recording into NAME.jsonl; an existing recording of that name is continued. */
    public static String start(MinecraftServer srv, String n) {
        if (on) return "Es läuft schon eine Aufnahme: " + name + ".";
        if (!validName(n)) return "Name nur aus Buchstaben, Ziffern, Punkt, Strich und Unterstrich, höchstens 64 Zeichen.";
        Path file = dir().resolve(n + ".jsonl");
        Path players = dir().resolve(n + ".players.tsv");
        int session;
        try {
            Files.createDirectories(dir());
            session = Files.exists(file) ? sessions(file) + 1 : 1;
            salt = salt(players);
            writer = new BenchWriter(file, players);
        } catch (IOException e) {
            KronwerkeCore.LOGGER.warn("Bench: could not open {}: {}", file, e.toString());
            return "Konnte " + file + " nicht öffnen: " + e.getMessage();
        }
        server = srv;
        name = n;
        phase = "start";
        HASHES.clear();
        LAST.clear();
        BYTES.clear();
        GCS.clear();
        listenGc();
        lines = 0;
        selfTotalMs = selfMaxMs = 0;
        tickedNanosTotal = 0;
        tickedTotal = 0;
        tickCount = 0;
        pending = null;
        collect = false;
        tickStart = 0;
        startNanos = windowStart = System.nanoTime();
        startEpoch = System.currentTimeMillis();
        lastServerCpu = THREADS.isCurrentThreadCpuTimeSupported() ? THREADS.getCurrentThreadCpuTime() : -1;
        lastProcessCpu = processCpu();
        for (ServerLevel level : srv.getAllLevels()) {
            ((BenchCounters.Level) level).kronwerke$takeTickedChunks();
            ((BenchCounters.Level) level).kronwerke$tickedNow().clear();
        }
        for (ServerPlayer p : srv.getPlayerList().getPlayers()) {
            ((BenchCounters.Player) p).kronwerke$takeChunksSent();
            attach(p);
        }
        writer.raw(header(srv, session));
        on = true;
        if (KronwerkeConfig.BENCH_SPARK.get()) {
            spark = BenchSpark.start(srv, dir().resolve(n), KronwerkeConfig.BENCH_SPARK_ARGS.get(), phase, Bench::sparkSaved);
            if (spark == null) KronwerkeCore.LOGGER.info("Bench: spark is not installed, no profiles");
        }
        KronwerkeCore.LOGGER.info("Bench: recording {} (session {}) to {}", n, session, file);
        return "Aufnahme " + n + " läuft (Sitzung " + session + "), Datei kronwerke/bench/" + n + ".jsonl"
                + (spark != null ? ", spark-Profile je Phase in kronwerke/bench/" + n + "/" : "") + ".";
    }

    /** Writes a mark (the name of the phase that begins now) and cuts the spark profile there. */
    public static String mark(String text) {
        if (!on) return "Es läuft keine Aufnahme.";
        String t = text.strip();
        if (t.isEmpty()) return "Die Marke braucht einen Text.";
        String profile = spark != null ? spark.cut(t) : null;
        writer.raw("{\"type\":\"mark\",\"t\":" + System.currentTimeMillis() + ",\"s\":" + BenchWriter.num(sinceStart(), 3)
                + ",\"tick\":" + server.getTickCount() + ",\"text\":" + BenchWriter.str(t) + ",\"profile\":" + BenchWriter.str(profile) + "}");
        phase = t;
        KronwerkeCore.LOGGER.info("Bench: mark '{}' at {} s", t, String.format(java.util.Locale.ROOT, "%.1f", sinceStart()));
        return "Marke gesetzt: " + t + " (" + Math.round(sinceStart()) + " s).";
    }

    public static String stop() {
        if (!on) return "Es läuft keine Aufnahme.";
        on = false;
        String profile = spark != null ? spark.end() : null;
        spark = null;
        writer.raw("{\"type\":\"stop\",\"t\":" + System.currentTimeMillis() + ",\"s\":" + BenchWriter.num(sinceStart(), 3)
                + ",\"profile\":" + BenchWriter.str(profile)
                + ",\"lines\":" + lines + ",\"selfMeanMs\":" + BenchWriter.num(lines == 0 ? 0 : selfTotalMs / lines, 3)
                + ",\"selfMaxMs\":" + BenchWriter.num(selfMaxMs, 3) + "}");
        writer.close();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) ByteCounter.remove(channel(p));
        BYTES.clear();
        String n = name;
        String status = summary();
        KronwerkeCore.LOGGER.info("Bench: stopped {}: {}", n, status);
        writer = null;
        return "Aufnahme " + n + " beendet. " + status;
    }

    public static String status() {
        if (!on) return "Keine Aufnahme. Start: /kw bench start <name>.";
        return "Aufnahme " + name + ", Phase \"" + phase + "\", " + Math.round(sinceStart()) + " s. " + summary();
    }

    private static String summary() {
        double mean = lines == 0 ? 0 : selfTotalMs / lines;
        double perTick = tickedTotal == 0 ? 0 : selfTotalMs / tickedTotal;
        return String.format(java.util.Locale.ROOT, "%d Zeilen, %.0f KiB. Eigene Kosten: %.2f ms pro Sekunde im Mittel (%.3f ms pro Tick), höchstens %.2f ms in einem Tick.",
                lines, writer == null ? 0 : writer.bytes / 1024.0, mean, perTick, selfMaxMs);
    }

    private static double sinceStart() {
        return (System.nanoTime() - startNanos) / 1e9;
    }

    // ---- ticks

    public static void tickBegin() {
        tickStart = System.nanoTime();
    }

    public static void tickEnd() {
        if (tickStart == 0) return; // started in the middle of this tick
        long now = System.nanoTime();
        if (tickCount == ticks.length) ticks = Arrays.copyOf(ticks, ticks.length * 2);
        ticks[tickCount++] = now - tickStart;
        tickedNanosTotal += now - tickStart;
        tickedTotal++;
        Sample s = pending;
        if (s == null) return;
        pending = null;
        s.ticks = Arrays.copyOf(ticks, tickCount);
        s.windowNanos = now - windowStart;
        windowStart = now;
        tickCount = 0;
        writer.sample(s);
    }

    /** At the end of every tick: once a second has passed, gather the sample. */
    public static void onTickEnd(MinecraftServer srv) {
        if (!on || srv != server) return;
        long now = System.nanoTime();
        if (now - windowStart < SECOND || pending != null) return;
        if (!collect) {
            // the sample comes at the end of the next tick, which notes the chunks it ticks
            collect = true;
            return;
        }
        long t0 = System.nanoTime();
        Sample s;
        try {
            s = gather(srv, now);
        } catch (RuntimeException e) {
            // a recorder must never take the server down; one missing line shows in the file
            KronwerkeCore.LOGGER.warn("Bench: could not gather a sample", e);
            return;
        } finally {
            collect = false;
            for (ServerLevel level : srv.getAllLevels()) ((BenchCounters.Level) level).kronwerke$tickedNow().clear();
        }
        s.selfNanos = System.nanoTime() - t0;
        double ms = s.selfNanos / 1e6;
        selfTotalMs += ms;
        selfMaxMs = Math.max(selfMaxMs, ms);
        lines++;
        pending = s;
    }

    // ---- players coming and going

    public static void onLogin(ServerPlayer p) {
        if (on) attach(p);
    }

    public static void onLogout(ServerPlayer p) {
        if (!on) return;
        BYTES.remove(p.getUUID());
        LAST.remove(p.getUUID());
    }

    private static void attach(ServerPlayer p) {
        hash(p);
        if (p instanceof LoadBot) return;
        ByteCounter c = ByteCounter.on(channel(p));
        if (c != null) BYTES.put(p.getUUID(), c);
    }

    private static io.netty.channel.Channel channel(ServerPlayer p) {
        try {
            return p.connection == null ? null : p.connection.getConnection().channel();
        } catch (RuntimeException e) {
            return null;
        }
    }

    // ---- the sample

    private static Sample gather(MinecraftServer srv, long now) {
        Sample s = new Sample();
        s.parts[0] = System.nanoTime();
        s.epochMs = System.currentTimeMillis();
        s.seconds = (now - startNanos) / 1e9;
        s.tick = srv.getTickCount();
        if (lastServerCpu >= 0) {
            long cpu = THREADS.getCurrentThreadCpuTime();
            s.serverCpuNanos = cpu - lastServerCpu;
            lastServerCpu = cpu;
        }
        long pcpu = processCpu();
        if (pcpu >= 0 && lastProcessCpu >= 0) s.processCpuNanos = pcpu - lastProcessCpu;
        lastProcessCpu = pcpu;
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        s.heapUsed = heap.getUsed();
        s.heapCommitted = heap.getCommitted();
        s.heapMax = heap.getMax();
        s.liveAfterGc = liveAfterGc;
        for (Sample.Gc g; (g = GCS.poll()) != null; ) s.gcs.add(g);

        s.parts[0] = System.nanoTime() - s.parts[0];
        for (ServerLevel level : srv.getAllLevels()) gatherLevel(level, s);
        return s;
    }

    private static void gatherLevel(ServerLevel level, Sample s) {
        long t = System.nanoTime();
        Sample.Dim d = new Sample.Dim();
        d.id = level.dimension().location().toString();
        ChunkMap map = level.getChunkSource().chunkMap;
        DistanceManager dm = map.getDistanceManager();
        d.view = ((BenchChunkMapAccessor) map).kronwerke$viewDistance();
        d.sim = ((BenchDistanceAccessor) dm).kronwerke$simulationDistance();
        d.randomTickSpeed = level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
        d.spawnChunks = dm.getNaturalSpawnChunkCount();
        d.tickedChunks = ((BenchCounters.Level) level).kronwerke$takeTickedChunks();
        LongOpenHashSet tickedNow = ((BenchCounters.Level) level).kronwerke$tickedNow();
        d.tickedNow = tickedNow.size();
        for (ChunkHolder h : ((BenchChunkMapAccessor) map).kronwerke$chunks()) {
            d.holders++;
            if (!h.getFullStatus().isOrAfter(FullChunkStatus.FULL)) continue;
            d.full++;
            LevelChunk c = h.getTickingChunk();
            if (c == null) continue;
            d.ticking++;
            if (!dm.inBlockTickingRange(h.getPos().toLong())) continue;
            d.blockTicking++;
            for (LevelChunkSection sec : c.getSections()) {
                if (sec.isRandomlyTicking()) d.randomSections++;
            }
        }
        d.blockEntities = ((BenchLevelAccessor) level).kronwerke$blockEntityTickers().size();

        long t1 = System.nanoTime();
        s.parts[1] += t1 - t;
        // mobs per chunk, for the players' surroundings below
        Long2IntOpenHashMap hostileAt = new Long2IntOpenHashMap(), passiveAt = new Long2IntOpenHashMap();
        long lastChunk = Long.MIN_VALUE;
        boolean lastTicking = false;
        for (Entity e : level.getAllEntities()) {
            d.entities++;
            long key = ChunkPos.asLong(e.getBlockX() >> 4, e.getBlockZ() >> 4);
            if (key != lastChunk) {
                lastChunk = key;
                lastTicking = dm.inEntityTickingRange(key);
            }
            if (!lastTicking) continue;
            d.entitiesTicking++;
            if (e instanceof ServerPlayer) d.players++;
            else if (e instanceof Mob mob) {
                if (mob.getType().getCategory() == MobCategory.MONSTER) {
                    d.hostile++;
                    hostileAt.addTo(key, 1);
                } else {
                    d.passive++;
                    passiveAt.addTo(key, 1);
                }
            } else if (e instanceof ItemEntity) d.items++;
            else if (e instanceof ExperienceOrb) d.xp++;
            else d.other++;
        }
        s.dims.add(d);
        long t2 = System.nanoTime();
        s.parts[2] += t2 - t1;

        List<ServerPlayer> players = level.players();
        if (players.isEmpty()) return;
        // how many players keep each chunk ticking, and how many see it
        int reach = d.sim + 1; // block ticking reaches one chunk beyond the simulation distance
        Long2IntOpenHashMap simCount = new Long2IntOpenHashMap(players.size() * (2 * reach + 1) * (2 * reach + 1));
        Long2IntOpenHashMap viewCount = new Long2IntOpenHashMap(players.size() * 500);
        List<Sample.Player> rows = new ArrayList<>(players.size());
        for (ServerPlayer p : players) {
            Sample.Player r = new Sample.Player();
            rows.add(r);
            ChunkPos c = p.chunkPosition();
            for (int x = c.x - reach; x <= c.x + reach; x++) {
                for (int z = c.z - reach; z <= c.z + reach; z++) {
                    long key = ChunkPos.asLong(x, z);
                    if (!dm.inBlockTickingRange(key)) continue;
                    simCount.addTo(key, 1);
                    r.sim++;
                }
            }
            if (p.getChunkTrackingView() instanceof ChunkTrackingView.Positioned v) {
                int vd = v.viewDistance();
                ChunkPos vc = v.center();
                for (int x = vc.x - vd - 1; x <= vc.x + vd + 1; x++) {
                    for (int z = vc.z - vd - 1; z <= vc.z + vd + 1; z++) {
                        if (!ChunkTrackingView.isInViewDistance(vc.x, vc.z, vd, x, z)) continue;
                        viewCount.addTo(ChunkPos.asLong(x, z), 1);
                        r.view++;
                    }
                }
            }
        }
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            Sample.Player r = rows.get(i);
            r.id = hash(p);
            r.dim = d.id;
            r.bot = p instanceof LoadBot;
            r.spectator = p.gameMode.getGameModeForPlayer() == GameType.SPECTATOR;
            r.x = p.getBlockX();
            r.y = p.getBlockY();
            r.z = p.getBlockZ();
            r.ping = p.connection == null ? -1 : p.connection.latency();
            ChunkPos c = p.chunkPosition();
            for (int x = c.x - reach; x <= c.x + reach; x++) {
                for (int z = c.z - reach; z <= c.z + reach; z++) {
                    long key = ChunkPos.asLong(x, z);
                    int k = simCount.get(key);
                    if (k == 0) continue;
                    if (tickedNow.contains(key)) {
                        r.ticked++;
                        r.tickedShare += 1.0 / k;
                        if (k == 1) r.tickedExcl++;
                    }
                    int h = hostileAt.get(key), m = passiveAt.get(key);
                    r.hostile += h;
                    r.passive += m;
                    r.simShare += 1.0 / k;
                    r.mobsShare += (h + m) / (double) k;
                    if (k == 1) {
                        r.simExcl++;
                        r.mobsExcl += h + m;
                    }
                }
            }
            if (p.getChunkTrackingView() instanceof ChunkTrackingView.Positioned v) {
                int vd = v.viewDistance();
                ChunkPos vc = v.center();
                for (int x = vc.x - vd - 1; x <= vc.x + vd + 1; x++) {
                    for (int z = vc.z - vd - 1; z <= vc.z + vd + 1; z++) {
                        if (!ChunkTrackingView.isInViewDistance(vc.x, vc.z, vd, x, z)) continue;
                        int k = viewCount.get(ChunkPos.asLong(x, z));
                        r.viewShare += 1.0 / k;
                        if (k == 1) r.viewExcl++;
                    }
                }
                // other players inside this one's view: what the entity tracker pairs up
                for (ServerPlayer o : players) {
                    if (o == p) continue;
                    ChunkPos oc = o.chunkPosition();
                    if (Math.abs(oc.x - vc.x) <= vd && Math.abs(oc.z - vc.z) <= vd) r.near++;
                }
            }
            r.sent = ((BenchCounters.Player) p).kronwerke$takeChunksSent();
            ByteCounter bc = BYTES.get(p.getUUID());
            if (bc != null) r.bytes = bc.take();
            Last last = LAST.get(p.getUUID());
            long now = System.nanoTime();
            if (last != null && last.dim().equals(d.id)) {
                double dx = p.getX() - last.x(), dy = p.getY() - last.y(), dz = p.getZ() - last.z();
                r.speed = Math.sqrt(dx * dx + dy * dy + dz * dz) / ((now - last.nanos()) / 1e9);
            } else if (last != null) r.changedDim = true;
            LAST.put(p.getUUID(), new Last(p.getX(), p.getY(), p.getZ(), d.id, now));
        }
        s.players.addAll(rows);
        s.parts[3] += System.nanoTime() - t2;
    }

    // ---- players under a hash

    private static String hash(ServerPlayer p) {
        String h = HASHES.get(p.getUUID());
        if (h != null) return h;
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(salt);
            md.update(p.getUUID().toString().getBytes(StandardCharsets.UTF_8));
            h = HexFormat.of().formatHex(md.digest(), 0, 6);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        HASHES.put(p.getUUID(), h);
        writer.player(h + "\t" + p.getUUID() + "\t" + p.getGameProfile().getName() + "\t" + (p instanceof LoadBot ? "bot" : "player")
                + "\t" + LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME));
        return h;
    }

    /** The recording's salt, kept in the first line of its players file so a continued recording keeps its hashes. */
    private static byte[] salt(Path players) throws IOException {
        if (Files.exists(players)) {
            for (String line : Files.readAllLines(players, StandardCharsets.UTF_8)) {
                if (line.startsWith("# salt ")) return HexFormat.of().parseHex(line.substring(7).strip());
            }
        }
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        Files.writeString(players, "# salt " + HexFormat.of().formatHex(b) + "\n# hash\tuuid\tname\tkind\tfirst seen\n"
                + "# This file names the players behind the hashes of the recording. It stays on the server.\n", StandardCharsets.UTF_8);
        return b;
    }

    private static int sessions(Path file) throws IOException {
        int n = 0;
        try (var lines = Files.lines(file, StandardCharsets.UTF_8)) {
            n = (int) lines.filter(l -> l.startsWith("{\"type\":\"start\"")).count();
        }
        return n;
    }

    private static String header(MinecraftServer srv, int session) {
        StringBuilder b = new StringBuilder("{\"type\":\"start\",\"t\":").append(startEpoch);
        b.append(",\"name\":").append(BenchWriter.str(name)).append(",\"session\":").append(session);
        b.append(",\"mc\":").append(BenchWriter.str(SharedConstants.getCurrentVersion().getName()));
        b.append(",\"core\":").append(BenchWriter.str(ModList.get().getModContainerById(KronwerkeCore.MOD_ID).map(m -> m.getModInfo().getVersion().toString()).orElse("?")));
        b.append(",\"mods\":").append(ModList.get().size());
        b.append(",\"cpus\":").append(Runtime.getRuntime().availableProcessors());
        b.append(",\"heapMaxMb\":").append(Runtime.getRuntime().maxMemory() / (1024 * 1024));
        b.append(",\"gcs\":[");
        List<GarbageCollectorMXBean> gcs = ManagementFactory.getGarbageCollectorMXBeans();
        for (int i = 0; i < gcs.size(); i++) b.append(i > 0 ? "," : "").append(BenchWriter.str(gcs.get(i).getName()));
        b.append("],\"jvm\":[");
        List<String> args = ManagementFactory.getRuntimeMXBean().getInputArguments().stream().filter(a -> a.startsWith("-X") || a.startsWith("-XX")).toList();
        for (int i = 0; i < args.size(); i++) b.append(i > 0 ? "," : "").append(BenchWriter.str(args.get(i)));
        b.append("],\"viewDistance\":").append(srv.getPlayerList().getViewDistance());
        b.append(",\"simDistance\":").append(srv.getPlayerList().getSimulationDistance());
        b.append(",\"maxPlayers\":").append(srv.getMaxPlayers());
        b.append(",\"spark\":").append(KronwerkeConfig.BENCH_SPARK.get() && BenchSpark.available());
        b.append('}');
        return b.toString();
    }

    private static void sparkSaved(String file) {
        BenchWriter w = writer;
        if (w == null) return;
        w.raw("{\"type\":\"spark\",\"t\":" + System.currentTimeMillis() + ",\"file\":" + BenchWriter.str(file) + "}");
    }

    // ---- JVM

    private static long processCpu() {
        if (ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os) {
            long t = os.getProcessCpuTime();
            return t < 0 ? -1 : t;
        }
        return -1;
    }

    /** Collects every collection the JVM reports while recording: pauses, and the heap left after the big ones. */
    private static void listenGc() {
        if (gcListening) return;
        gcListening = true;
        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans()) {
            if (!(bean instanceof NotificationEmitter emitter)) continue;
            emitter.addNotificationListener((n, handback) -> {
                if (!on || !GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION.equals(n.getType())) return;
                GarbageCollectionNotificationInfo info = GarbageCollectionNotificationInfo.from((CompositeData) n.getUserData());
                String gc = info.getGcName();
                long after = 0;
                for (MemoryUsage u : info.getGcInfo().getMemoryUsageAfterGc().values()) after += u.getUsed();
                boolean pause = gc.contains("Pause") || !(gc.contains("Cycles") || gc.contains("Concurrent"));
                boolean major = gc.contains("Major") || gc.contains("Old") || gc.contains("MarkSweep") || gc.contains("Full")
                        || info.getGcAction().contains("major");
                // the heap after a full collection is the live set; ZGC's pauses fall mid-cycle and say nothing about it
                if (major && !gc.contains("Pauses")) liveAfterGc = after;
                GCS.add(new Sample.Gc(gc, info.getGcAction(), info.getGcCause(), info.getGcInfo().getDuration(), pause, after));
            }, null, null);
        }
    }

    /** Name for a recording started with the server. */
    public static String autoName() {
        String n = KronwerkeConfig.BENCH_NAME.get().strip();
        if (!n.isEmpty()) return n;
        return "auto-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmm"));
    }
}
