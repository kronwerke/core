package de.kronwerke.core.bench;

import de.kronwerke.core.KronwerkeCore;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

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

/**
 * Cuts a recording into spark profiles, one per phase. spark 1.10 has no API for its profiler,
 * so this runs its commands as the console would: every mark stops the running profiler with
 * --save-to-file and starts the next one. Nothing is uploaded.
 *
 * spark announces the saved file only to the console and to players, not to the source that
 * ran the command, so the file is found in spark's folder instead: the first new profile after
 * a stop is the one it wrote, and it is moved next to the recording, named after its phase.
 */
final class BenchSpark {
    private static final Path SPARK = FMLPaths.CONFIGDIR.get().resolve("spark");
    private static final Set<Path> CLAIMED = new HashSet<>();
    private final MinecraftServer server;
    private final Path dir;
    private final String args;
    private final Consumer<String> event;
    private int number;
    private String phase;

    private BenchSpark(MinecraftServer server, Path dir, String args, Consumer<String> event) {
        this.server = server;
        this.dir = dir;
        this.args = args;
        this.event = event;
    }

    static boolean available() {
        return ModList.get().isLoaded("spark");
    }

    /** Starts the first profile; null when spark is not there. */
    static BenchSpark start(MinecraftServer server, Path dir, String args, String phase, Consumer<String> event) {
        if (!available()) return null;
        BenchSpark s = new BenchSpark(server, dir, args, event);
        s.begin(phase);
        return s;
    }

    /** Ends the profile of the phase that ran and starts one for the next; returns where the ended one will lie. */
    String cut(String next) {
        String ended = end();
        // the stop unsets the active profiler at once and saves on spark's threads; spark then
        // restarts its background profiler, which the next start stops again
        server.execute(() -> begin(next));
        return ended;
    }

    /** Stops and saves the running profile; returns where it will lie once spark has written it. */
    String end() {
        long since = System.currentTimeMillis() - 2000;
        Path target = dir.resolve(String.format(Locale.ROOT, "%02d-%s.sparkprofile", number, slug(phase)));
        run("spark profiler stop --save-to-file --comment " + comment(phase));
        Thread t = new Thread(() -> claim(since, target), "Kronwerke bench spark");
        t.setDaemon(true);
        t.start();
        return FMLPaths.GAMEDIR.get().relativize(target).toString();
    }

    private void begin(String phase) {
        this.phase = phase;
        number++;
        run("spark profiler start " + args);
    }

    private void run(String command) {
        CommandSource sink = new CommandSource() {
            @Override
            public void sendSystemMessage(Component message) {
                KronwerkeCore.LOGGER.info("Bench spark: {}", message.getString());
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
        CommandSourceStack src = new CommandSourceStack(sink, Vec3.ZERO, Vec2.ZERO, server.overworld(), 4, "Server", Component.literal("Server"), server, null);
        server.getCommands().performPrefixedCommand(src, command);
    }

    /** Waits up to two minutes for spark to write the profile, then moves it. */
    private void claim(long since, Path target) {
        long until = System.currentTimeMillis() + 120_000;
        long lastSize = -1;
        Path found = null;
        while (System.currentTimeMillis() < until) {
            try {
                Thread.sleep(500);
            } catch (InterruptedException e) {
                return;
            }
            if (found == null) found = newest(since);
            if (found == null) continue;
            try {
                long size = Files.size(found);
                if (size > 0 && size == lastSize) break; // written completely
                lastSize = size;
            } catch (IOException e) {
                found = null;
            }
        }
        if (found == null) {
            KronwerkeCore.LOGGER.warn("Bench: spark wrote no profile for {} within two minutes", target.getFileName());
            return;
        }
        try {
            Files.createDirectories(dir);
            Files.move(found, target, StandardCopyOption.REPLACE_EXISTING);
            event.accept(FMLPaths.GAMEDIR.get().relativize(target).toString());
        } catch (IOException | RuntimeException e) {
            KronwerkeCore.LOGGER.warn("Bench: could not move {} to {}: {}", found, target, e.toString());
            event.accept(found.toString());
        }
    }

    /** The oldest profile in spark's folder written since then that no stop has taken yet. */
    private static Path newest(long since) {
        if (!Files.isDirectory(SPARK)) return null;
        try (Stream<Path> files = Files.list(SPARK)) {
            List<Path> fresh = files.filter(f -> f.getFileName().toString().endsWith(".sparkprofile"))
                    .filter(f -> modified(f) >= since).sorted(Comparator.comparingLong(BenchSpark::modified)).toList();
            synchronized (CLAIMED) {
                for (Path f : fresh) {
                    if (CLAIMED.add(f)) return f;
                }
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
        if (s.length() > 40) s = s.substring(0, 40);
        return s.isEmpty() ? "phase" : s;
    }

    /** spark reads the words up to the next flag as the comment. */
    private static String comment(String s) {
        String c = s == null ? "" : s.replace("--", "-").strip();
        return c.isEmpty() ? "phase" : c;
    }
}
