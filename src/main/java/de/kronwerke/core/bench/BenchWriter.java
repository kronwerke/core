package de.kronwerke.core.bench;

import de.kronwerke.core.KronwerkeCore;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Writes a recording on a thread of its own: the server thread only hands over the gathered
 * numbers. Every line is flushed, so a crash loses at most the line being written.
 */
final class BenchWriter {
    private static final double MB = 1024.0 * 1024.0;
    private final ExecutorService thread = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Kronwerke bench writer");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private final BufferedWriter out;
    private final Path players;
    volatile long bytes;

    BenchWriter(Path file, Path players) throws IOException {
        Files.createDirectories(file.getParent());
        this.out = Files.newBufferedWriter(file, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        this.bytes = Files.size(file);
        this.players = players;
    }

    void sample(Sample s) {
        thread.execute(() -> line(json(s)));
    }

    /** A line that is ready, like a mark: it keeps its place between the samples. */
    void raw(String json) {
        thread.execute(() -> line(json));
    }

    /** One line of the separate file that says whose hash is whose. */
    void player(String line) {
        thread.execute(() -> {
            try {
                Files.writeString(players, line + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException e) {
                KronwerkeCore.LOGGER.warn("Bench: could not write {}: {}", players, e.toString());
            }
        });
    }

    void close() {
        thread.execute(() -> {
            try {
                out.close();
            } catch (IOException e) {
                KronwerkeCore.LOGGER.warn("Bench: could not close the recording: {}", e.toString());
            }
        });
        thread.shutdown();
        try {
            if (!thread.awaitTermination(10, TimeUnit.SECONDS)) KronwerkeCore.LOGGER.warn("Bench: the writer did not finish in time");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void line(String json) {
        try {
            out.write(json);
            out.write('\n');
            out.flush();
            bytes += json.length() + 1;
        } catch (IOException e) {
            KronwerkeCore.LOGGER.warn("Bench: could not write the recording: {}", e.toString());
        }
    }

    static String json(Sample s) {
        StringBuilder b = new StringBuilder(2048 + s.players.size() * 220);
        b.append("{\"type\":\"s\",\"t\":").append(s.epochMs);
        b.append(",\"s\":").append(num(s.seconds, 3));
        b.append(",\"tick\":").append(s.tick);
        b.append(",\"win\":").append(num(s.windowNanos / 1e6, 2));
        b.append(",\"mspt\":[");
        for (int i = 0; i < s.ticks.length; i++) {
            if (i > 0) b.append(',');
            b.append(num(s.ticks[i] / 1e6, 3));
        }
        b.append("],\"self\":").append(num(s.selfNanos / 1e6, 3));
        b.append(",\"selfParts\":[");
        for (int i = 0; i < s.parts.length; i++) b.append(i > 0 ? "," : "").append(num(s.parts[i] / 1e6, 3));
        b.append(']');
        b.append(",\"cpu\":{\"server\":").append(s.serverCpuNanos < 0 ? "null" : num(s.serverCpuNanos / 1e6, 1));
        b.append(",\"process\":").append(s.processCpuNanos < 0 ? "null" : num(s.processCpuNanos / 1e6, 1)).append('}');
        b.append(",\"mem\":{\"used\":").append(num(s.heapUsed / MB, 1));
        b.append(",\"committed\":").append(num(s.heapCommitted / MB, 1));
        b.append(",\"max\":").append(num(s.heapMax / MB, 1));
        b.append(",\"live\":").append(s.liveAfterGc < 0 ? "null" : num(s.liveAfterGc / MB, 1)).append('}');
        b.append(",\"gc\":[");
        for (int i = 0; i < s.gcs.size(); i++) {
            Sample.Gc g = s.gcs.get(i);
            if (i > 0) b.append(',');
            b.append("{\"n\":");
            str(b, g.name());
            b.append(",\"a\":");
            str(b, g.action());
            b.append(",\"c\":");
            str(b, g.cause());
            b.append(",\"ms\":").append(num(g.ms(), 3)).append(",\"pause\":").append(g.pause());
            b.append(",\"after\":").append(num(g.after() / MB, 1)).append('}');
        }
        b.append("],\"dims\":{");
        for (int i = 0; i < s.dims.size(); i++) {
            Sample.Dim d = s.dims.get(i);
            if (i > 0) b.append(',');
            str(b, d.id);
            b.append(":{\"view\":").append(d.view).append(",\"sim\":").append(d.sim).append(",\"rts\":").append(d.randomTickSpeed);
            b.append(",\"holders\":").append(d.holders).append(",\"full\":").append(d.full).append(",\"ticking\":").append(d.ticking);
            b.append(",\"blockTicking\":").append(d.blockTicking).append(",\"spawn\":").append(d.spawnChunks);
            b.append(",\"randomSections\":").append(d.randomSections).append(",\"ticked\":").append(d.tickedChunks)
                    .append(",\"tickedNow\":").append(d.tickedNow);
            b.append(",\"be\":").append(d.blockEntities);
            b.append(",\"ent\":").append(d.entities).append(",\"entTicking\":").append(d.entitiesTicking);
            b.append(",\"players\":").append(d.players).append(",\"hostile\":").append(d.hostile).append(",\"passive\":").append(d.passive);
            b.append(",\"items\":").append(d.items).append(",\"xp\":").append(d.xp).append(",\"other\":").append(d.other).append('}');
        }
        b.append("},\"p\":[");
        for (int i = 0; i < s.players.size(); i++) {
            Sample.Player p = s.players.get(i);
            if (i > 0) b.append(',');
            b.append("{\"id\":");
            str(b, p.id);
            b.append(",\"d\":");
            str(b, p.dim);
            if (p.bot) b.append(",\"bot\":true");
            if (p.spectator) b.append(",\"spec\":true");
            if (p.changedDim) b.append(",\"dimChange\":true");
            b.append(",\"x\":").append(p.x).append(",\"y\":").append(p.y).append(",\"z\":").append(p.z);
            b.append(",\"v\":").append(p.speed < 0 ? "null" : num(p.speed, 2));
            b.append(",\"sim\":").append(p.sim).append(",\"simX\":").append(p.simExcl).append(",\"simS\":").append(num(p.simShare, 1));
            b.append(",\"tk\":").append(p.ticked).append(",\"tkX\":").append(p.tickedExcl).append(",\"tkS\":").append(num(p.tickedShare, 1));
            b.append(",\"view\":").append(p.view).append(",\"viewX\":").append(p.viewExcl).append(",\"viewS\":").append(num(p.viewShare, 1));
            b.append(",\"hostile\":").append(p.hostile).append(",\"passive\":").append(p.passive);
            b.append(",\"mobsX\":").append(p.mobsExcl).append(",\"mobsS\":").append(num(p.mobsShare, 1));
            b.append(",\"near\":").append(p.near).append(",\"sent\":").append(p.sent);
            b.append(",\"bytes\":").append(p.bytes < 0 ? "null" : Long.toString(p.bytes));
            b.append(",\"ping\":").append(p.ping).append('}');
        }
        b.append("]}");
        return b.toString();
    }

    static String num(double v, int places) {
        if (Double.isNaN(v) || Double.isInfinite(v)) return "null";
        if (v == Math.rint(v) && Math.abs(v) < 1e15) return Long.toString((long) v);
        return String.format(Locale.ROOT, "%." + places + "f", v);
    }

    static void str(StringBuilder b, String s) {
        if (s == null) {
            b.append("null");
            return;
        }
        b.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> {
                    if (c < 0x20) b.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        b.append('"');
    }

    static String str(String s) {
        StringBuilder b = new StringBuilder(s == null ? 4 : s.length() + 2);
        str(b, s);
        return b.toString();
    }
}
