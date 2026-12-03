package de.kronwerke.starter;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import cpw.mods.modlauncher.api.IEnvironment;
import cpw.mods.modlauncher.api.ITransformationService;
import cpw.mods.modlauncher.api.ITransformer;

/**
 * Runs the pack's sync before the game looks for its mods.
 *
 * The launcher of the game loads this jar from the mods folder as an early service. At that
 * moment no mod file is open yet, so the sync may replace any of them. The sync is a jar of
 * its own outside the mods folder (kronwerke/updater/sync.jar) and runs as a process of its
 * own: it can show a window on every system, and it can be replaced, which this jar cannot
 * while the game runs. A new sync arrives as sync.jar.new and is swapped in here.
 *
 * Whatever goes wrong here, the game starts: with the pack as it is.
 */
public final class Starter implements ITransformationService {
    private static boolean ran;

    @Override
    public String name() {
        return "kronwerke_starter";
    }

    @Override
    public void initialize(IEnvironment environment) {
        if (ran) return;
        ran = true;
        try {
            Path game = environment.getProperty(IEnvironment.Keys.GAMEDIR.get()).orElse(Path.of("")).toAbsolutePath().normalize();
            run(game);
        } catch (Throwable t) {
            System.err.println("[Kronwerke] the pack was not synced: " + t);
        }
    }

    private static void run(Path game) throws Exception {
        if (Files.exists(game.resolve("server.properties"))) return;       // a server is kept up to date by its launcher
        Path dir = game.resolve("kronwerke").resolve("updater");
        Path jar = dir.resolve("sync.jar"), next = dir.resolve("sync.jar.new");
        if (Files.isRegularFile(next)) Files.move(next, jar, StandardCopyOption.REPLACE_EXISTING);
        if (!Files.isRegularFile(jar)) return;
        String java = ProcessHandle.current().info().command().orElseGet(() -> Path.of(System.getProperty("java.home"), "bin", "java").toString());
        ProcessBuilder sync = new ProcessBuilder(java, "-Xmx256m", "-cp", jar.toString(), "de.kronwerke.sync.Main", game.toString());
        sync.directory(game.toFile());
        sync.redirectErrorStream(true);
        sync.redirectOutput(dir.resolve("last.log").toFile());
        Process p = sync.start();
        if (!p.waitFor(30, TimeUnit.MINUTES)) p.destroyForcibly();
    }

    @Override
    public void onLoad(IEnvironment environment, Set<String> otherServices) {
    }

    @Override
    public List<? extends ITransformer<?>> transformers() {
        return List.of();
    }
}
