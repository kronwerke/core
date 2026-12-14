package de.kronwerke.core.client;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.jar.JarFile;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.pack.PackVersion;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

/**
 * An update of the pack in the running game (asked by Samuel on 04.12.2026: a start of the
 * game takes close to two minutes, so an update should not cost one where it need not).
 *
 * Most of what changes between two versions of the pack is no mod file: menus, pictures and
 * texts, quests, recipes, settings of the server. None of that is held open by the game, and
 * the game can take it in as it is. So the pack's sync (the updater project, the same program
 * the game's start runs) is asked from here to go to the server's version, with the list of
 * what may change in a running game. It answers "live" and does it, or "restart" and touches
 * nothing; then the old way stands: the game closes and its next start syncs.
 *
 * What may change, and what the game does afterwards, is the table below. Anything not in it
 * needs a start: every mod file first of all, and every setting file of a mod, because nobody
 * can say for all of them that they are read again.
 */
public final class LiveUpdate {
    /** What the game does after a file of this kind changed. */
    public enum After { NOTHING, RESOURCES, MENUS }

    public enum Kind { LIVE, RESTART, UP_TO_DATE, FAILED }

    /** What the sync answered. version: the server's; after: what the changed files ask for; detail: for the log. */
    public record Result(Kind kind, String version, Set<After> after, String detail) {
    }

    private static final Map<String, After> RULES = new LinkedHashMap<>();
    static {
        RULES.put("kronwerke/pack.json", After.NOTHING);              // the version; read again below
        RULES.put("kronwerke/updater/sync.jar", After.NOTHING);       // arrives as sync.jar.new, the next start swaps it in
        // only a server reads these; a game that plays on one carries them along
        RULES.put("kubejs/data/", After.NOTHING);
        RULES.put("kubejs/server_scripts/", After.NOTHING);
        RULES.put("config/ftbquests/", After.NOTHING);
        RULES.put("config/servercore/", After.NOTHING);
        RULES.put("journeymap/server/", After.NOTHING);
        RULES.put("config/kronwerke-common.toml", After.NOTHING);     // Core reads it again by itself
        RULES.put("config/defaultoptions/", After.NOTHING);           // only a first start reads them
        RULES.put("kubejs/assets/", After.RESOURCES);
        RULES.put("kubejs/client_scripts/", After.RESOURCES);
        RULES.put("config/fancymenu/", After.MENUS);
    }
    private static final Object ONE_AT_A_TIME = new Object();

    private LiveUpdate() {
    }

    /** Asks whether the way to this version (the server's) can be gone in the running game. Changes nothing. */
    public static CompletableFuture<Result> plan(String version) {
        return run("--plan", version);
    }

    /** Goes to this version (the server's) if that can be done in the running game. */
    public static CompletableFuture<Result> apply(String version) {
        return run("--live", version);
    }

    private static CompletableFuture<Result> run(String mode, String version) {
        CompletableFuture<Result> out = new CompletableFuture<>();
        Thread t = new Thread(() -> {
            try {
                synchronized (ONE_AT_A_TIME) {
                    out.complete(sync(mode, version));
                }
            } catch (Throwable e) {
                KronwerkeCore.LOGGER.warn("Pack update: the sync could not be run", e);
                out.complete(new Result(Kind.FAILED, "", Set.of(), e.toString()));
            }
        }, "Kronwerke pack update");
        t.setDaemon(true);
        t.start();
        return out;
    }

    private static Result sync(String mode, String version) throws Exception {
        Path game = FMLPaths.GAMEDIR.get().toAbsolutePath().normalize();
        Path dir = game.resolve("kronwerke").resolve("updater");
        Path jar = dir.resolve("sync.jar");
        if (!knowsLive(jar)) return new Result(Kind.RESTART, "", Set.of(), "no sync that knows the running game");
        String java = ProcessHandle.current().info().command().orElseGet(() -> Path.of(System.getProperty("java.home"), "bin", "java").toString());
        ProcessBuilder pb = new ProcessBuilder(java, "-Xmx256m", "-cp", jar.toString(), "de.kronwerke.sync.Main", game.toString(), mode, "--to", version, "--allow", String.join(";", RULES.keySet()));
        pb.directory(game.toFile());
        pb.redirectErrorStream(true);
        Process p = pb.start();
        List<String> lines = new ArrayList<>();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(p.getInputStream(), StandardCharsets.UTF_8))) {
            for (String line; (line = in.readLine()) != null; ) lines.add(line);
        }
        if (!p.waitFor(10, TimeUnit.MINUTES)) p.destroyForcibly();
        try {
            Files.write(dir.resolve("live.log"), lines, StandardCharsets.UTF_8);
        } catch (Exception e) {
            KronwerkeCore.LOGGER.debug("Pack update: live.log could not be written", e);
        }
        Result r = read(lines);
        KronwerkeCore.LOGGER.info("Pack update ({}): {} {} {}", mode.substring(2), r.kind(), r.version(), r.detail());
        return r;
    }

    /** The sync's answer out of its lines; the last word it said counts. */
    static Result read(List<String> lines) {
        Set<After> after = EnumSet.noneOf(After.class);
        Result r = new Result(Kind.FAILED, "", Set.of(), "the sync said nothing");
        int changed = 0;
        for (String line : lines) {
            if (!line.startsWith("KW ")) continue;
            String[] w = line.substring(3).split(" ", 4);
            switch (w[0]) {
                case "CHANGED" -> {
                    changed++;
                    if (w.length > 1) after.add(after(line.substring("KW CHANGED ".length())));
                }
                case "LIVE" -> r = new Result(Kind.LIVE, w.length > 1 ? w[1] : "", Set.of(), w.length > 3 ? w[2] + " files, " + w[3] + " bytes" : "");
                case "DONE" -> r = new Result(Kind.LIVE, w.length > 1 ? w[1] : "", Set.copyOf(after), changed + " files");
                case "RESTART" -> r = new Result(Kind.RESTART, w.length > 1 ? w[1] : "", Set.of(), w.length > 3 ? w[2] + " files need a start, the first: " + w[3] : "");
                case "UPTODATE" -> r = new Result(Kind.UP_TO_DATE, w.length > 1 ? w[1] : "", Set.of(), "");
                case "FAILED" -> r = new Result(Kind.FAILED, "", Set.copyOf(after), line.substring(3));
                default -> { }
            }
        }
        return r;
    }

    static After after(String path) {
        for (Map.Entry<String, After> rule : RULES.entrySet()) {
            String a = rule.getKey();
            if (a.endsWith("/") ? path.startsWith(a) : path.equals(a)) return rule.getValue();
        }
        return After.NOTHING;
    }

    /** The first sync (1.0.0) knew only the start: called with more words it would have synced everything at once. */
    private static boolean knowsLive(Path jar) {
        if (!Files.isRegularFile(jar)) return false;
        try (JarFile f = new JarFile(jar.toFile())) {
            String v = f.getManifest() == null ? null : f.getManifest().getMainAttributes().getValue("Implementation-Version");
            if (v == null) return false;
            String[] n = v.split("\\.");
            int major = Integer.parseInt(n[0]), minor = n.length > 1 ? Integer.parseInt(n[1]) : 0;
            return major > 1 || (major == 1 && minor >= 1);
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Lets the game take in what a live update changed; on the game's thread. Done when the game
     * shows the new state (the reload of the pictures and texts takes its while and has its own screen).
     */
    public static CompletableFuture<Void> takeIn(Set<After> after) {
        Minecraft mc = Minecraft.getInstance();
        PackVersion.reload();
        VersionLabel.forget();
        if (after.contains(After.MENUS)) menus();
        return after.contains(After.RESOURCES) ? mc.reloadResourcePacks() : CompletableFuture.completedFuture(null);
    }

    /** FancyMenu reads its layouts and their pictures again; what its own "reload" in the editor's menu does. */
    private static void menus() {
        if (!ModList.get().isLoaded("fancymenu")) return;
        try {
            Class.forName("de.keksuccino.fancymenu.customization.ScreenCustomization").getMethod("reloadFancyMenu").invoke(null);
        } catch (Throwable t) {
            KronwerkeCore.LOGGER.warn("Pack update: FancyMenu could not be asked to read its menus again; they are new after the next start", t);
        }
    }
}
