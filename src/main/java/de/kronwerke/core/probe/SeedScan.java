package de.kronwerke.core.probe;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;

import de.kronwerke.core.KronwerkeCore;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/**
 * Looks through seeds for a place to build a spawn on: a plateau, a level area of about 200
 * by 200 blocks that lies clearly higher than the land around it.
 *
 * It never generates a world. For every seed it works out, with the pack's world generation
 * as this server has loaded it, how high the ground is at points of a grid: first coarsely
 * over the whole search area, then finely where the coarse points are level and high. It
 * reads the height off the terrain's shape, which is quick, and has the generator itself
 * confirm a hit.
 *
 * {@code /kwseeds <first> <count> [radius] [threads]} on a server started with
 * {@code -Dkronwerke.seedscan=true}; without it the command does not exist. The hits go to
 * {@code kronwerke/seedscan/<first>-<count>.csv}, best first. A hit is a candidate, not a
 * verdict: what stands on the plateau (trees, a village, a lake) only a generated world shows.
 *
 * {@code /kwseeds map <seed> <x> <z> [half] [step]} writes the generator's own heights and
 * the biomes of the square around a place to {@code kronwerke/seedscan/map-<seed>.txt}, for
 * drawing a map of a candidate (tools/seeds/map.py).
 */
public final class SeedScan {
    public static final boolean ON = Boolean.getBoolean("kronwerke.seedscan");

    private static final int COARSE = 64, FINE = 16, HALF = 7;       // the fine grid is 15 by 15 points, 224 blocks across
    private static final int SEA = 63, TOP = 320, BOTTOM = -64;
    private static final double SOLID = 0.390625;       // the density the game itself takes for ground when it estimates the surface

    /** How many places passed the fine look, over all scans: tells a strict test from a wrong one. */
    private static final AtomicInteger FINE_OK = new AtomicInteger();

    private record Hit(long seed, int x, int z, int height, int level, int drop, int water, String biome, int score) {
    }

    private SeedScan() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> d) {
        if (!ON) return;
        d.register(Commands.literal("kwseeds").requires(s -> s.hasPermission(4))
                .then(Commands.literal("check").then(Commands.argument("seed", LongArgumentType.longArg()).executes(c -> check(c.getSource(), LongArgumentType.getLong(c, "seed")))))
                .then(Commands.literal("map").then(Commands.argument("seed", LongArgumentType.longArg())
                        .then(Commands.argument("x", IntegerArgumentType.integer()).then(Commands.argument("z", IntegerArgumentType.integer())
                                .executes(c -> map(c.getSource(), LongArgumentType.getLong(c, "seed"), IntegerArgumentType.getInteger(c, "x"), IntegerArgumentType.getInteger(c, "z"), 320, 4))
                                .then(Commands.argument("half", IntegerArgumentType.integer(64, 4096)).then(Commands.argument("step", IntegerArgumentType.integer(1, 64))
                                        .executes(c -> map(c.getSource(), LongArgumentType.getLong(c, "seed"), IntegerArgumentType.getInteger(c, "x"), IntegerArgumentType.getInteger(c, "z"),
                                                IntegerArgumentType.getInteger(c, "half"), IntegerArgumentType.getInteger(c, "step")))))))))
                .then(Commands.argument("first", LongArgumentType.longArg())
                        .then(Commands.argument("count", IntegerArgumentType.integer(1, 10_000_000))
                                .executes(c -> start(c.getSource(), LongArgumentType.getLong(c, "first"), IntegerArgumentType.getInteger(c, "count"), 512, 0))
                                .then(Commands.argument("radius", IntegerArgumentType.integer(128, 8192))
                                        .executes(c -> start(c.getSource(), LongArgumentType.getLong(c, "first"), IntegerArgumentType.getInteger(c, "count"),
                                                IntegerArgumentType.getInteger(c, "radius"), 0))
                                        .then(Commands.argument("threads", IntegerArgumentType.integer(1, 64))
                                                .executes(c -> start(c.getSource(), LongArgumentType.getLong(c, "first"), IntegerArgumentType.getInteger(c, "count"),
                                                        IntegerArgumentType.getInteger(c, "radius"), IntegerArgumentType.getInteger(c, "threads"))))))));
    }

    private static int start(CommandSourceStack source, long first, int count, int radius, int threads) {
        MinecraftServer server = source.getServer();
        ServerLevel level = server.overworld();
        if (!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator gen)) {
            source.sendFailure(Component.literal("The overworld has no noise generator"));
            return 0;
        }
        int n = threads > 0 ? threads : Math.max(1, Runtime.getRuntime().availableProcessors());
        HolderGetter<NormalNoise.NoiseParameters> noises = server.registryAccess().lookupOrThrow(Registries.NOISE);
        Path out = server.getServerDirectory().resolve("kronwerke").resolve("seedscan").resolve(first + "-" + count + ".csv");
        List<Hit> hits = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger done = new AtomicInteger();
        long began = System.nanoTime();
        ExecutorService pool = Executors.newFixedThreadPool(n, r -> {
            Thread t = new Thread(r, "kw-seedscan");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        for (int i = 0; i < count; i++) {
            long seed = first + i;
            pool.execute(() -> {
                try {
                    Hit h = scan(gen, noises, level, seed, radius);
                    if (h != null) hits.add(h);
                } catch (RuntimeException e) {
                    KronwerkeCore.LOGGER.warn("seedscan: seed {} failed", seed, e);
                }
                int d = done.incrementAndGet();
                if (d % 50 == 0 || d == count) {
                    double min = (System.nanoTime() - began) / 6e10;
                    KronwerkeCore.LOGGER.info("seedscan: {} of {} seeds, {} hits ({} places passed the fine look), {} seeds a minute", d, count, hits.size(), FINE_OK.get(), String.format("%.0f", d / min));
                    write(out, hits);
                }
            });
        }
        pool.shutdown();
        source.sendSuccess(() -> Component.literal("Scanning " + count + " seeds from " + first + " within " + radius + " blocks of the origin on " + n + " threads"), false);
        return count;
    }

    /**
     * The ground's height from the terrain's shape alone, without the generator's finer
     * noise: far quicker than asking the generator for a column, and within a few blocks of
     * it. The scan looks with this and has the generator confirm what it finds.
     */
    private static int quick(DensityFunction shape, int x, int z) {
        // the shape is solid below the surface and air above it, so halving finds it in nine steps
        int lo = BOTTOM, hi = TOP;
        while (hi - lo > 1) {
            int m = (lo + hi) / 2;
            if (shape.compute(new DensityFunction.SinglePointContext(x, m, z)) > SOLID) lo = m;
            else hi = m;
        }
        return lo;
    }

    /** How well and how fast the quick height agrees with the generator's, on 300 points of one seed. */
    private static int check(CommandSourceStack source, long seed) {
        MinecraftServer server = source.getServer();
        ServerLevel level = server.overworld();
        if (!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator gen)) return 0;
        RandomState state = RandomState.create(gen.generatorSettings().value(), server.registryAccess().lookupOrThrow(Registries.NOISE), seed);
        DensityFunction shape = state.router().initialDensityWithoutJaggedness();
        java.util.Random r = new java.util.Random(seed);
        int n = 300;
        int[] xs = new int[n], zs = new int[n], a = new int[n], b = new int[n];
        for (int i = 0; i < n; i++) {
            xs[i] = r.nextInt(4000) - 2000;
            zs[i] = r.nextInt(4000) - 2000;
        }
        long t0 = System.nanoTime();
        for (int i = 0; i < n; i++) a[i] = gen.getBaseHeight(xs[i], zs[i], Heightmap.Types.OCEAN_FLOOR_WG, level, state);
        long t1 = System.nanoTime();
        for (int i = 0; i < n; i++) b[i] = quick(shape, xs[i], zs[i]);
        long t2 = System.nanoTime();
        // only land counts: under the sea the two mean different things
        double sum = 0, sq = 0;
        int land = 0, within3 = 0;
        for (int i = 0; i < n; i++) {
            if (a[i] < SEA) continue;
            land++;
            sum += b[i] - a[i];
        }
        double bias = land == 0 ? 0 : sum / land;
        for (int i = 0; i < n; i++) {
            if (a[i] < SEA) continue;
            double d = b[i] - a[i] - bias;
            sq += d * d;
            if (Math.abs(d) <= 3) within3++;
        }
        String line = String.format("seedscan check %d: generator %.2f ms a point, quick %.3f ms; on %d land points quick is %.1f blocks off on average, spread %.1f, %d%% within 3 of that", seed,
                (t1 - t0) / 1e6 / n, (t2 - t1) / 1e6 / n, land, bias, Math.sqrt(sq / Math.max(1, land)), land == 0 ? 0 : within3 * 100 / land);
        KronwerkeCore.LOGGER.info(line);
        source.sendSuccess(() -> Component.literal(line), false);
        return 1;
    }

    /**
     * The land around a place as the generator makes it: the height of the ground (below 63 it
     * lies under water) and the biome, on a grid. The file's first line is
     * "seed x z half step n", then n rows of heights, the biomes' names on one line and n rows
     * of indexes into them; rows run north to south.
     */
    private static int map(CommandSourceStack source, long seed, int x, int z, int half, int step) {
        MinecraftServer server = source.getServer();
        ServerLevel level = server.overworld();
        if (!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator gen)) return 0;
        RandomState state = RandomState.create(gen.generatorSettings().value(), server.registryAccess().lookupOrThrow(Registries.NOISE), seed);
        int n = half * 2 / step + 1;
        int[][] ground = new int[n][n], biome = new int[n][n];
        List<String> names = Collections.synchronizedList(new ArrayList<>());
        Path out = server.getServerDirectory().resolve("kronwerke").resolve("seedscan").resolve("map-" + seed + ".txt");
        int threads = Math.max(1, Runtime.getRuntime().availableProcessors());
        ExecutorService pool = Executors.newFixedThreadPool(threads, r -> {
            Thread t = new Thread(r, "kw-seedmap");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        AtomicInteger left = new AtomicInteger(n);
        long began = System.nanoTime();
        for (int row = 0; row < n; row++) {
            int j = row;
            pool.execute(() -> {
                try {
                    int bz = z - half + j * step;
                    for (int i = 0; i < n; i++) {
                        int bx = x - half + i * step;
                        ground[j][i] = gen.getBaseHeight(bx, bz, Heightmap.Types.OCEAN_FLOOR_WG, level, state);
                        Holder<Biome> b = gen.getBiomeSource().getNoiseBiome(bx >> 2, Math.max(ground[j][i], SEA) >> 2, bz >> 2, state.sampler());
                        String name = b.unwrapKey().map(key -> key.location().toString()).orElse("?");
                        synchronized (names) {
                            int at = names.indexOf(name);
                            if (at < 0) {
                                names.add(name);
                                at = names.size() - 1;
                            }
                            biome[j][i] = at;
                        }
                    }
                } catch (RuntimeException e) {
                    KronwerkeCore.LOGGER.warn("seedscan: map row {} of seed {} failed", j, seed, e);
                }
                if (left.decrementAndGet() > 0) return;
                StringBuilder sb = new StringBuilder().append(seed).append(' ').append(x).append(' ').append(z).append(' ').append(half).append(' ').append(step).append(' ').append(n).append('\n');
                for (int[] r : ground) {
                    for (int i = 0; i < n; i++) sb.append(i == 0 ? "" : " ").append(r[i]);
                    sb.append('\n');
                }
                sb.append(String.join(" ", names)).append('\n');
                for (int[] r : biome) {
                    for (int i = 0; i < n; i++) sb.append(i == 0 ? "" : " ").append(r[i]);
                    sb.append('\n');
                }
                try {
                    Files.createDirectories(out.getParent());
                    Files.writeString(out, sb.toString(), StandardCharsets.UTF_8);
                    KronwerkeCore.LOGGER.info("seedscan: map of seed {} at {} {} written to {} in {} s", seed, x, z, out, String.format("%.0f", (System.nanoTime() - began) / 1e9));
                } catch (IOException e) {
                    KronwerkeCore.LOGGER.warn("seedscan: cannot write {}", out, e);
                }
            });
        }
        pool.shutdown();
        source.sendSuccess(() -> Component.literal("Mapping seed " + seed + " around " + x + " " + z + ": " + n + " by " + n + " points on " + threads + " threads"), false);
        return n;
    }

    private static void write(Path out, List<Hit> hits) {
        List<Hit> sorted;
        synchronized (hits) {
            sorted = new ArrayList<>(hits);
        }
        sorted.sort((a, b) -> Integer.compare(b.score(), a.score()));
        StringBuilder sb = new StringBuilder("seed,x,z,height,level_percent,drop,water_percent,biome,score\n");
        for (Hit h : sorted) {
            sb.append(h.seed()).append(',').append(h.x()).append(',').append(h.z()).append(',').append(h.height()).append(',').append(h.level()).append(',')
                    .append(h.drop()).append(',').append(h.water()).append(',').append(h.biome()).append(',').append(h.score()).append('\n');
        }
        try {
            Files.createDirectories(out.getParent());
            Files.writeString(out, sb.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            KronwerkeCore.LOGGER.warn("seedscan: cannot write {}", out, e);
        }
    }

    /** The best plateau of one seed within the radius, or null. */
    private static Hit scan(NoiseBasedChunkGenerator gen, HolderGetter<NormalNoise.NoiseParameters> noises, ServerLevel level, long seed, int radius) {
        RandomState state = RandomState.create(gen.generatorSettings().value(), noises, seed);
        DensityFunction shape = state.router().initialDensityWithoutJaggedness();
        int cells = radius * 2 / COARSE + 1;
        int[][] h = new int[cells][cells];
        for (int i = 0; i < cells; i++) {
            for (int j = 0; j < cells; j++) {
                h[i][j] = quick(shape, -radius + i * COARSE, -radius + j * COARSE);
            }
        }
        Hit best = null;
        for (int i = 2; i < cells - 2; i++) {
            for (int j = 2; j < cells - 2; j++) {
                int c = h[i][j];
                if (c < SEA + 12) continue;
                // level: the point and its eight neighbours within three blocks of each other
                int lo = c, hi = c;
                for (int a = -1; a <= 1; a++) {
                    for (int b = -1; b <= 1; b++) {
                        lo = Math.min(lo, h[i + a][j + b]);
                        hi = Math.max(hi, h[i + a][j + b]);
                    }
                }
                if (hi - lo > 5) continue;
                Hit hit = fine(gen, level, state, shape, seed, -radius + i * COARSE, -radius + j * COARSE);
                if (hit != null && (best == null || hit.score() > best.score())) best = hit;
            }
        }
        return best;
    }

    /** Looks closely at one place: how level 224 by 224 blocks around it are, and how far the land around it drops. */
    private static Hit fine(NoiseBasedChunkGenerator gen, ServerLevel level, RandomState state, DensityFunction shape, long seed, int x, int z) {
        int n = HALF * 2 + 1;
        int[] hs = new int[n * n];
        int water = 0, k = 0;
        for (int a = -HALF; a <= HALF; a++) {
            for (int b = -HALF; b <= HALF; b++) {
                int y = quick(shape, x + a * FINE, z + b * FINE);
                hs[k++] = y;
                if (y < SEA) water++;
            }
        }
        int[] sorted = hs.clone();
        Arrays.sort(sorted);
        int median = sorted[sorted.length / 2];
        int flat = 0;
        for (int y : hs) if (Math.abs(y - median) <= 2) flat++;
        int levelPercent = flat * 100 / hs.length;
        if (levelPercent < 80) return null;
        // the land around: sixteen points on a ring 200 blocks out
        int sum = 0, higher = 0;
        for (int s = 0; s < 16; s++) {
            double ang = s * Math.PI / 8;
            int y = quick(shape, x + (int) (Math.cos(ang) * 200), z + (int) (Math.sin(ang) * 200));
            sum += y;
            if (y > median + 4) higher++;
        }
        int drop = median - sum / 16;
        if (drop < 10 || higher > 3) return null;         // a plateau stands above its surroundings on nearly every side
        // the generator has the last word: 25 points of its own on the plateau
        FINE_OK.incrementAndGet();
        int[] real = new int[25];
        int q = 0;
        for (int a = -2; a <= 2; a++) {
            for (int b = -2; b <= 2; b++) real[q++] = gen.getBaseHeight(x + a * 48, z + b * 48, Heightmap.Types.OCEAN_FLOOR_WG, level, state);
        }
        int[] realSorted = real.clone();
        Arrays.sort(realSorted);
        int realMedian = realSorted[12], agree = 0;
        for (int y : real) if (Math.abs(y - realMedian) <= 4) agree++;
        if (agree < 20) return null;
        median = realMedian;
        Holder<Biome> biome = gen.getBiomeSource().getNoiseBiome(x >> 2, median >> 2, z >> 2, state.sampler());
        String name = biome.unwrapKey().map(key -> key.location().toString()).orElse("?");
        int far = (int) Math.sqrt((double) x * x + (double) z * z);
        int score = levelPercent * 2 + Math.min(drop, 60) * 2 - far / 16 - water * 2;
        return new Hit(seed, x, z, median, levelPercent, drop, water * 100 / hs.length, name, score);
    }
}
