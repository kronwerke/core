package de.kronwerke.core.client.npc;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.npc.NpcStore;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The villagers' files as this game has them: told by the server which there are (npc/NpcStore),
 * kept in kronwerke/cache/npc under their hash, so a file is fetched once and a changed file
 * is simply another one. What is not here yet is not there: a figure appears when its model
 * and texture have come, a line is spoken without its voice until the voice has come.
 */
public final class NpcFiles {
    private static Map<String, NpcStore.File> current = Map.of();
    /** Files on their way: what has come of each so far. */
    private static final Map<String, ByteArrayOutputStream> COMING = new HashMap<>();
    private static int wanted, got;

    private NpcFiles() {
    }

    private static Path cache() {
        return FMLPaths.GAMEDIR.get().resolve("kronwerke").resolve("cache").resolve("npc");
    }

    private static boolean have(NpcStore.File f) {
        Path p = cache().resolve(f.hash());
        try {
            return Files.isRegularFile(p) && Files.size(p) == f.size();
        } catch (Exception e) {
            return false;
        }
    }

    /** The server's list: from now on these are the villagers' files. Asks for what is missing. */
    public static void manifest(NpcStore.Manifest m) {
        Map<String, NpcStore.File> now = new HashMap<>();
        List<String> want = new ArrayList<>();
        for (NpcStore.File f : m.files()) {
            if (!f.hash().matches("[0-9a-f]{40}")) continue;
            now.put(f.path(), f);
            if (!have(f) && !want.contains(f.hash())) want.add(f.hash());
        }
        current = now;
        keep(now);
        COMING.clear();
        wanted = want.size();
        got = 0;
        NpcAssets.forget();
        KronwerkeCore.LOGGER.info("npc: the server has {} files, {} of them new to this game", now.size(), want.size());
        if (!want.isEmpty()) PacketDistributor.sendToServer(new NpcStore.Want(want));
    }

    /**
     * The cache keeps what a server named within the last thirty days: a file the list names is marked as used
     * today, and what was not named for that long goes. So another server's villagers are not lost by joining this one.
     */
    private static void keep(Map<String, NpcStore.File> now) {
        try {
            Path dir = cache();
            if (!Files.isDirectory(dir)) return;
            java.util.Set<String> named = new java.util.HashSet<>();
            for (NpcStore.File f : now.values()) named.add(f.hash());
            long today = System.currentTimeMillis(), old = today - 30L * 24 * 60 * 60 * 1000;
            try (var list = Files.list(dir)) {
                for (Path p : (Iterable<Path>) list::iterator) {
                    if (named.contains(p.getFileName().toString())) Files.setLastModifiedTime(p, java.nio.file.attribute.FileTime.fromMillis(today));
                    else if (Files.getLastModifiedTime(p).toMillis() < old) Files.delete(p);
                }
            }
        } catch (Exception e) {
            KronwerkeCore.LOGGER.debug("npc: the cache could not be tidied", e);
        }
    }

    /** A piece of a file. The last piece of a file puts it into the cache, if it is what its hash says. */
    public static void data(NpcStore.Data d) {
        if (!d.hash().matches("[0-9a-f]{40}") || d.total() < 0 || d.total() > (8 << 20)) return;
        ByteArrayOutputStream buf = d.offset() == 0 ? new ByteArrayOutputStream(Math.max(32, d.total())) : COMING.get(d.hash());
        if (buf == null || buf.size() != d.offset()) {
            COMING.remove(d.hash());
            return;
        }
        buf.writeBytes(d.bytes());
        if (buf.size() < d.total()) {
            COMING.put(d.hash(), buf);
            return;
        }
        COMING.remove(d.hash());
        try {
            byte[] all = buf.toByteArray();
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(all));
            if (!hash.equals(d.hash())) {
                KronwerkeCore.LOGGER.warn("npc: a file came that is not what its hash says; left out");
                return;
            }
            Path dir = cache();
            Files.createDirectories(dir);
            Path tmp = dir.resolve(hash + ".part");
            Files.write(tmp, all);
            Files.move(tmp, dir.resolve(hash), StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            KronwerkeCore.LOGGER.warn("npc: a file could not be kept", e);
            return;
        }
        got++;
        boolean voice = true;
        for (NpcStore.File f : current.values()) if (f.hash().equals(d.hash()) && !f.path().contains("/voice/")) voice = false;
        if (!voice) NpcAssets.forget();          // a figure, a movement or lines: read anew with it; a voice is looked up when spoken
        if (got == wanted) KronwerkeCore.LOGGER.info("npc: all {} new files are here", got);
    }

    /** A villager's file in this game's cache, or null while it has not come (or the server has none such). */
    public static Path file(String kind, String name) {
        NpcStore.File f = current.get(kind + "/" + name);
        if (f == null) return null;
        Path p = cache().resolve(f.hash());
        return Files.isRegularFile(p) ? p : null;
    }

    /** The hash of a villager's file as the server has it now, or null. */
    public static String hash(String kind, String name) {
        NpcStore.File f = current.get(kind + "/" + name);
        return f == null ? null : f.hash();
    }

    /** How many villagers the server has (a folder with a model). */
    public static int villagers() {
        int n = 0;
        for (String path : current.keySet()) if (path.endsWith("/model.json") && path.indexOf('/') == path.lastIndexOf('/')) n++;
        return n;
    }

    /** Left the server: its villagers are not the next one's. */
    public static void left() {
        current = Map.of();
        COMING.clear();
        NpcAssets.forget();
    }
}
