package de.kronwerke.core.event;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

import de.kronwerke.core.KronwerkeCore;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

/**
 * One spark profile per phase of the evening. spark's API (1.10) has its statistics but no
 * profiler, so this runs spark's commands as the console would: a new phase stops the running
 * profiler with --save-to-file and starts the next. Nothing is uploaded, nobody is told.
 *
 * spark names the saved file only in its answer to players and the console, so the file is
 * found in spark's folder instead: the first profile written there after a stop that nobody
 * claimed yet is that stop's, and it is moved next to the bench file, named after its phase.
 * spark names its files by the second, so a profile is saved and moved away before the next
 * one starts: two phases changed within a second would otherwise write into one file.
 */
final class EventSpark {
    private static final Path SPARK = FMLPaths.CONFIGDIR.get().resolve("spark");
    private static final Set<Path> CLAIMED = new HashSet<>();
    private final MinecraftServer server;
    private final Path dir;
    private final Consumer<String> saved;
    private int number;
    private String phase;
    /** A profile is being saved; the next one starts when it is moved. */
    private volatile boolean saving;
    /** The phase to profile once the save is done, or null for none. */
    private volatile String next;

    private EventSpark(MinecraftServer server, Path dir, Consumer<String> saved) {
        this.server = server;
        this.dir = dir;
        this.saved = saved;
        // after a restart the numbers go on, so no profile of the day is written over
        try (Stream<Path> files = Files.isDirectory(dir) ? Files.list(dir) : Stream.empty()) {
            number = (int) files.filter(f -> f.getFileName().toString().endsWith(".sparkprofile")).count();
        } catch (IOException e) {
            number = 0;
        }
    }

    static boolean available() {
        return ModList.get().isLoaded("spark");
    }

    /** Starts the first profile; null without spark. */
    static EventSpark start(MinecraftServer server, Path dir, String phase, Consumer<String> saved) {
        if (!available()) return null;
        EventSpark s = new EventSpark(server, dir, saved);
        s.begin(phase);
        return s;
    }

    /**
     * Ends the profile of the phase that ran and starts the next one once it is saved; returns
     * where the ended one will lie. A phase that begins while a save is still running gets no
     * profile of its own (it was shorter than the save): the next starts after the save.
     */
    String cut(String next) {
        this.next = next;
        if (saving) return null;
        return stop();
    }

    /** Stops and saves the running profile, and starts none after it. */
    String end() {
        next = null;
        if (saving) return null;
        return stop();
    }

    private String stop() {
        if (phase == null) return null;
        long since = System.currentTimeMillis() - 2000;
        Path target = target();
        saving = true;
        run("spark profiler stop --save-to-file --comment kronwerke event " + slug(phase));
        phase = null;
        Thread t = new Thread(() -> {
            claim(since, target);
            saving = false;
            // the next profile starts on the server thread, after the file is out of spark's folder
            try {
                server.execute(() -> {
                    String n = next;
                    next = null;
                    if (n != null && phase == null && !saving) begin(n);
                });
            } catch (java.util.concurrent.RejectedExecutionException e) {
                // the server is stopping: no next profile
            }
        }, "Kronwerke event spark");
        t.setDaemon(true);
        t.start();
        return FMLPaths.GAMEDIR.get().relativize(target).toString();
    }

    /**
     * The same while the server stops, waiting here until spark has written the file: spark
     * shuts itself down after this (its own listener comes later), and a profile still being
     * saved then is lost and leaves a profiler behind that keeps the server from stopping.
     */
    String endNow() {
        next = null;
        // a save still running finishes first (its thread moves the file); then no profile runs any more
        for (long until = System.currentTimeMillis() + 30_000; saving && System.currentTimeMillis() < until; ) {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                break;
            }
        }
        if (phase == null || saving) return null;
        long since = System.currentTimeMillis() - 2000;
        Path target = target();
        run("spark profiler stop --save-to-file --comment kronwerke event " + slug(phase));
        phase = null;
        return claim(since, target, 30_000) ? FMLPaths.GAMEDIR.get().relativize(target).toString() : null;
    }

    private Path target() {
        return dir.resolve(String.format(Locale.ROOT, "%02d-%s.sparkprofile", number, slug(phase)));
    }

    private void begin(String phase) {
        this.phase = phase;
        number++;
        run("spark profiler start");
    }

    private void run(String command) {
        CommandSource quiet = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                KronwerkeCore.LOGGER.debug("event bench, spark: {}", message.getString());
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        CommandSourceStack src = new CommandSourceStack(quiet, Vec3.ZERO, Vec2.ZERO, server.overworld(), 4, "Server", Component.literal("Server"), server, null);
        server.getCommands().performPrefixedCommand(src, command);
    }

    private void claim(long since, Path target) {
        claim(since, target, 120_000);
    }

    /** Waits so long for spark to write the profile, then moves it; whether it was there. */
    private boolean claim(long since, Path target, long wait) {
        long until = System.currentTimeMillis() + wait;
        long lastSize = -1;
        Path found = null;
        while (System.currentTimeMillis() < until) {
            try {
                Thread.sleep(250);
            } catch (InterruptedException e) {
                return false;
            }
            if (found == null) found = oldestNew(since);
            if (found == null) continue;
            try {
                long size = Files.size(found);
                if (size > 0 && size == lastSize) break;
                lastSize = size;
            } catch (IOException e) {
                found = null;
            }
        }
        if (found == null) {
            KronwerkeCore.LOGGER.warn("event bench: spark wrote no profile for {} within {} seconds", target.getFileName(), wait / 1000);
            return false;
        }
        try {
            Files.createDirectories(dir);
            Files.move(found, target, StandardCopyOption.REPLACE_EXISTING);
            saved.accept(FMLPaths.GAMEDIR.get().relativize(target).toString());
            return true;
        } catch (IOException | RuntimeException e) {
            KronwerkeCore.LOGGER.warn("event bench: could not move {} to {}: {}", found, target, e.toString());
            saved.accept(found.toString());
            return false;
        }
    }

    private static Path oldestNew(long since) {
        if (!Files.isDirectory(SPARK)) return null;
        try (Stream<Path> files = Files.list(SPARK)) {
            List<Path> fresh = files.filter(f -> f.getFileName().toString().endsWith(".sparkprofile")).filter(f -> modified(f) >= since)
                    .sorted(Comparator.comparingLong(EventSpark::modified)).toList();
            synchronized (CLAIMED) {
                for (Path f : fresh) if (CLAIMED.add(f)) return f;
            }
        } catch (IOException e) {
            return null;
        }
        return null;
    }

    private static long modified(Path f) {
        try {
            return Files.getLastModifiedTime(f).toMillis();
        } catch (IOException e) {
            return 0;
        }
    }

    static String slug(String phase) {
        String s = phase == null ? "" : phase.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return s.isEmpty() ? "phase" : s;
    }
}
