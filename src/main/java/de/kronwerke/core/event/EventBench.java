package de.kronwerke.core.event;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import de.kronwerke.core.KronwerkeCore;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * A quiet record of how the server fares during the evening: every ten seconds one line in
 * kronwerke/event/bench/DATE.csv (ticks per second, milliseconds per tick, memory, chunks and
 * entities per dimension, players, how many separate groups they stand in) and one line per
 * player in DATE-players.csv (where, doing what). Each phase of the evening (arrive, spread,
 * finale) is named in every line, gets a spark profile of its own, and the stop writes
 * DATE-summary.txt with the figures per phase. While the hunt runs, a line is named "boxes"
 * or "trains" by where most players are (in the stations' boxes, or riding and boarding),
 * so the summary shows arrive, boxes, trains and finale apart; the counts are in every line.
 *
 * The tick times are measured here from the start to the end of every server tick. Gathering
 * costs about a millisecond once every ten seconds on the server thread; writing is left to a
 * thread of its own.
 */
public final class EventBench {
    private static final long WINDOW = 10_000_000_000L;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static boolean listening;
    private static volatile boolean on;
    private static MinecraftServer server;
    private static String phase = "", date;
    private static Path dir;
    private static List<String> dims = List.of();
    private static ExecutorService out;
    private static EventSpark spark;
    private static long tickStart, windowStart, started;
    private static final List<Long> ticks = new ArrayList<>();
    private static final Map<String, Phase> phases = new LinkedHashMap<>();
    private static final List<String> profiles = new ArrayList<>();
    private static String last = "";

    /** What the summary says of a phase. */
    private static final class Phase {
        int lines;
        long seconds;
        double tpsSum, tpsMin = 20, msSum, msMax, heapMax, groupsSum;
        int groupsMax, playersMax, chunksMax, entitiesMax, biggestMax;
        final List<Double> ms = new ArrayList<>();
    }

    private EventBench() {
    }

    public static boolean running() {
        return on;
    }

    public static String file() {
        return dir == null ? "" : "kronwerke/event/bench/" + date + ".csv";
    }

    public static void start(MinecraftServer s, String firstPhase) {
        if (on) return;
        server = s;
        listen();
        date = LocalDate.now().toString();
        dir = EventMode.DIR.resolve("bench");
        dims = new ArrayList<>();
        for (ServerLevel l : s.getAllLevels()) dims.add(l.dimension().location().toString());
        out = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "Kronwerke event bench");
            t.setDaemon(true);
            return t;
        });
        phase = firstPhase;
        phases.clear();
        profiles.clear();
        started = System.nanoTime();
        windowStart = started;
        ticks.clear();
        on = true;
        Path csv = dir.resolve(date + ".csv"), players = dir.resolve(date + "-players.csv");
        StringBuilder head = new StringBuilder("time,seconds,phase,players,hunters,in_lobby,in_boxes,in_trains,boarding,tps,mspt_mean,mspt_p95,mspt_max,heap_used_mb,heap_max_mb,groups,biggest_group");
        for (String d : dims) head.append(",chunks_").append(col(d));
        for (String d : dims) head.append(",entities_").append(col(d));
        String header = head.toString();
        write(() -> {
            Files.createDirectories(dir);
            // a second start on the same day (a restart) goes on in the same file
            if (!Files.exists(csv)) Files.writeString(csv, header + "\n", StandardCharsets.UTF_8);
            if (!Files.exists(players)) Files.writeString(players, "time,seconds,phase,player,dim,x,y,z,state\n", StandardCharsets.UTF_8);
        });
        try {
            spark = EventSpark.start(s, dir.resolve(date), phase, path -> KronwerkeCore.LOGGER.info("event bench: spark profile saved as {}", path));
        } catch (RuntimeException e) {
            KronwerkeCore.LOGGER.warn("event bench: spark did not start: {}", e.toString());
        }
        KronwerkeCore.LOGGER.info("event bench: recording to {} ({}spark)", file(), spark == null ? "without " : "with ");
    }

    /** A new phase: named in the lines from now on, with a spark profile of its own. */
    public static void phase(String next) {
        if (!on || next.equals(phase)) return;
        sample(true);
        phase = next;
        if (spark != null) profile(spark.cut(next));
    }

    /**
     * Ends the record, saves the running profile and writes what each phase looked like. When
     * the server stops, this waits for the profile and the files: the server is about to go.
     */
    public static void stop(boolean serverStopping) {
        if (!on) return;
        sample(true);
        on = false;
        if (spark != null) profile(serverStopping ? spark.endNow() : spark.end());
        spark = null;
        Map<String, Phase> copy = new LinkedHashMap<>(phases);
        Path file = dir.resolve(date + "-summary.txt");
        long seconds = (System.nanoTime() - started) / 1_000_000_000L;
        write(() -> Files.writeString(file, summary(copy, seconds), StandardCharsets.UTF_8));
        out.shutdown();
        if (serverStopping) {
            try {
                out.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        KronwerkeCore.LOGGER.info("event bench: stopped, summary in kronwerke/event/bench/{}-summary.txt", date);
    }

    private static void listen() {
        if (listening) return;
        listening = true;
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre e) -> {
            if (on) tickStart = System.nanoTime();
        });
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (ServerTickEvent.Post e) -> {
            if (!on) return;
            long now = System.nanoTime();
            ticks.add(now - tickStart);
            if (now - windowStart >= WINDOW) sample(false);
        });
    }

    private static void sample(boolean partial) {
        long now = System.nanoTime();
        double secs = (now - windowStart) / 1e9;
        if (secs < 1 || ticks.isEmpty()) return;
        List<Long> t = new ArrayList<>(ticks);
        ticks.clear();
        windowStart = now;
        double tps = Math.min(20, t.size() / secs);
        double sum = 0, max = 0;
        List<Double> ms = new ArrayList<>();
        for (long n : t) {
            double m = n / 1e6;
            ms.add(m);
            sum += m;
            max = Math.max(max, m);
        }
        ms.sort(null);
        double mean = sum / ms.size(), p95 = ms.get(Math.min(ms.size() - 1, (int) Math.ceil(ms.size() * 0.95) - 1));
        Runtime rt = Runtime.getRuntime();
        double used = (rt.totalMemory() - rt.freeMemory()) / 1048576.0, heapMax = rt.maxMemory() / 1048576.0;
        Map<String, Integer> chunks = new LinkedHashMap<>(), entities = new LinkedHashMap<>();
        for (ServerLevel l : server.getAllLevels()) {
            String d = l.dimension().location().toString();
            chunks.put(d, l.getChunkSource().getLoadedChunksCount());
            int n = 0;
            for (var ignored : l.getAllEntities()) n++;
            entities.put(d, n);
        }
        List<ServerPlayer> players = new ArrayList<>(server.getPlayerList().getPlayers());
        int[] groups = groups(players, server.getPlayerList().getViewDistance() * 16);
        String stamp = LocalDateTime.now().format(TIME);
        long since = (now - started) / 1_000_000_000L;
        int hunters = 0;
        StringBuilder who = new StringBuilder();
        for (ServerPlayer p : players) {
            String state = EventMode.stateOf(p.getUUID());
            if (!state.isEmpty() && !state.equals("offline")) hunters++;
            who.append(String.format(Locale.ROOT, "%s,%d,%s,%s,%s,%.1f,%.1f,%.1f,%s%n", stamp, since, phase.equals("spread") ? "hunt" : phase, p.getGameProfile().getName(),
                    p.level().dimension().location(), p.getX(), p.getY(), p.getZ(), state));
        }
        // while the hunt runs, a line counts as the trains' when as many ride (or board) as are in the boxes, else as the boxes'
        int[] where = EventMode.where();
        String label = phase.equals("spread") ? (where[2] + where[3] >= where[1] && where[2] + where[3] > 0 ? "trains" : "boxes") : phase;
        StringBuilder line = new StringBuilder(String.format(Locale.ROOT, "%s,%d,%s,%d,%d,%d,%d,%d,%d,%.2f,%.2f,%.2f,%.2f,%.0f,%.0f,%d,%d", stamp, since, label, players.size(),
                hunters, where[0], where[1], where[2], where[3], tps, mean, p95, max, used, heapMax, groups[0], groups[1]));
        int chunkSum = 0, entitySum = 0;
        for (String d : dims) {
            int c = chunks.getOrDefault(d, 0);
            chunkSum += c;
            line.append(',').append(c);
        }
        for (String d : dims) {
            int c = entities.getOrDefault(d, 0);
            entitySum += c;
            line.append(',').append(c);
        }
        line.append('\n');
        Phase ph = phases.computeIfAbsent(label, k -> new Phase());
        ph.lines++;
        ph.seconds += Math.round(secs);
        ph.tpsSum += tps;
        ph.tpsMin = Math.min(ph.tpsMin, tps);
        ph.msSum += mean;
        ph.msMax = Math.max(ph.msMax, max);
        ph.ms.addAll(ms);
        ph.heapMax = Math.max(ph.heapMax, used);
        ph.groupsSum += groups[0];
        ph.groupsMax = Math.max(ph.groupsMax, groups[0]);
        ph.biggestMax = Math.max(ph.biggestMax, groups[1]);
        ph.playersMax = Math.max(ph.playersMax, players.size());
        ph.chunksMax = Math.max(ph.chunksMax, chunkSum);
        ph.entitiesMax = Math.max(ph.entitiesMax, entitySum);
        Path csv = dir.resolve(date + ".csv"), pf = dir.resolve(date + "-players.csv");
        String l = line.toString(), w = who.toString();
        last = l;
        write(() -> {
            append(csv, l);
            if (!w.isEmpty()) append(pf, w);
        });
    }

    /**
     * How many separate groups the players stand in and how big the biggest is: two players
     * are in one group when they are in the same dimension and within the view distance of
     * each other, and a group is everybody connected that way.
     */
    static int[] groups(List<ServerPlayer> players, double reach) {
        int n = players.size();
        int[] parent = new int[n];
        for (int i = 0; i < n; i++) parent[i] = i;
        for (int i = 0; i < n; i++) {
            ServerPlayer a = players.get(i);
            for (int j = i + 1; j < n; j++) {
                ServerPlayer b = players.get(j);
                if (a.level() != b.level()) continue;
                double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
                if (dx * dx + dz * dz <= reach * reach) parent[find(parent, i)] = find(parent, j);
            }
        }
        Map<Integer, Integer> sizes = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) sizes.merge(find(parent, i), 1, Integer::sum);
        int biggest = 0;
        for (int s : sizes.values()) biggest = Math.max(biggest, s);
        return new int[] {sizes.size(), biggest};
    }

    private static int find(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    private static String summary(Map<String, Phase> ps, long seconds) {
        StringBuilder b = new StringBuilder();
        b.append("Messung der Winterjagd am ").append(date).append(String.format(Locale.ROOT, ", %d Minuten aufgezeichnet.%n%n", seconds / 60));
        b.append(String.format(Locale.ROOT, "%-10s %7s %6s %6s %8s %8s %8s %8s %7s %8s %9s %8s%n", "Phase", "Minuten", "TPS", "TPSmin", "ms/Tick", "ms p95",
                "ms max", "Heap MB", "Spieler", "Gruppen", "groesste", "Chunks"));
        for (var e : ps.entrySet()) {
            Phase p = e.getValue();
            if (p.lines == 0) continue;
            List<Double> ms = new ArrayList<>(p.ms);
            ms.sort(null);
            double p95 = ms.isEmpty() ? 0 : ms.get(Math.min(ms.size() - 1, (int) Math.ceil(ms.size() * 0.95) - 1));
            b.append(String.format(Locale.ROOT, "%-10s %7.1f %6.1f %6.1f %8.1f %8.1f %8.0f %8.0f %7d %8.1f %9d %8d%n", e.getKey(), p.seconds / 60.0, p.tpsSum / p.lines,
                    p.tpsMin, p.msSum / p.lines, p95, p.msMax, p.heapMax, p.playersMax, p.groupsSum / p.lines, p.biggestMax, p.chunksMax));
        }
        b.append(String.format(Locale.ROOT, "%nGruppen: Spieler in derselben Dimension, die einander in Sichtweite sind (und alle, die so verbunden sind).%n"));
        b.append("Die Zahlen pro 10 Sekunden stehen in ").append(date).append(".csv, die Orte der Spieler in ").append(date).append("-players.csv.\n");
        synchronized (profiles) {
            if (profiles.isEmpty()) b.append("Ohne spark: keine Profile.\n");
            // spark writes them on its own threads within a few seconds; one missing is named in the log
            else for (String p : profiles) b.append("spark-Profil: ").append(p).append('\n');
        }
        return b.toString();
    }

    private static void profile(String path) {
        if (path == null) return;
        synchronized (profiles) {
            profiles.add(path);
        }
    }

    /** The last line written, for /kw event status. */
    public static String last() {
        return last;
    }

    private interface Io {
        void run() throws IOException;
    }

    private static void write(Io io) {
        if (out == null || out.isShutdown()) return;
        out.execute(() -> {
            try {
                io.run();
            } catch (IOException e) {
                KronwerkeCore.LOGGER.warn("event bench: could not write: {}", e.toString());
            }
        });
    }

    private static void append(Path f, String s) throws IOException {
        try (BufferedWriter w = Files.newBufferedWriter(f, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
            w.write(s);
        }
    }

    private static String col(String dim) {
        return dim.replace("minecraft:", "").replaceAll("[^a-zA-Z0-9]+", "_");
    }
}
