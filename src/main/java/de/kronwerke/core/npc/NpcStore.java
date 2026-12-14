package de.kronwerke.core.npc;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import de.kronwerke.core.KronwerkeCore;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Everything a villager is made of lies on the server and nowhere else (asked by Samuel on
 * 04.12.2026: the villagers will be worked on for months, and nobody is to update a game for
 * it): kronwerke/npc/&lt;kind&gt;/ in the server's folder, with model.json, texture.png,
 * anim/&lt;name&gt;.json, lines.json, acts.json and voice/&lt;line&gt;.ogg. The mod carries the machine
 * (figure, movement, speech) and not one file of a figure. The same folder holds what the
 * villagers say, want and unlock (talk.json, quests.json, village/; see docs/VILLAGE.md),
 * which the server reads itself (village/Village) and sends to no game.
 *
 * A game that joins is told the list: every file's path, hash and size. It keeps what it once
 * got under the hash (client/npc/NpcFiles), asks for what it lacks, and is sent that in pieces
 * at a pace that leaves the connection to the game. After "/kwnpc reload" the list goes out
 * again and the games in the world fetch what changed, while they play.
 *
 * The files get into the folder by hand (the console's file page) or with "/kwnpc pull &lt;set&gt;",
 * which fetches a zip (setting npc.source; a release of the repository that holds the figures)
 * and puts its content in the folder's place.
 */
public final class NpcStore {
    /** One file of a villager: its path below kronwerke/npc, the SHA-1 of its content, its size. */
    public record File(String path, String hash, int size) {
        public static final StreamCodec<ByteBuf, File> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(200), File::path, ByteBufCodecs.stringUtf8(40), File::hash,
                ByteBufCodecs.VAR_INT, File::size, File::new);
    }

    /** Server to game: what there is. */
    public record Manifest(List<File> files) implements CustomPacketPayload {
        public static final Type<Manifest> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "npc_manifest"));
        public static final StreamCodec<ByteBuf, Manifest> CODEC = StreamCodec.composite(File.CODEC.apply(ByteBufCodecs.list(MAX_FILES)), Manifest::files, Manifest::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Game to server: the hashes it lacks, in the order it wants them. */
    public record Want(List<String> hashes) implements CustomPacketPayload {
        public static final Type<Want> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "npc_want"));
        public static final StreamCodec<ByteBuf, Want> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(40).apply(ByteBufCodecs.list(MAX_FILES)), Want::hashes, Want::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server to game: a piece of a file. */
    public record Data(String hash, int offset, int total, byte[] bytes) implements CustomPacketPayload {
        public static final Type<Data> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "npc_data"));
        public static final StreamCodec<ByteBuf, Data> CODEC = StreamCodec.composite(ByteBufCodecs.stringUtf8(40), Data::hash, ByteBufCodecs.VAR_INT, Data::offset,
                ByteBufCodecs.VAR_INT, Data::total, ByteBufCodecs.byteArray(PIECE), Data::bytes, Data::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    private static final int MAX_FILES = 8192, MAX_SIZE = 8 << 20;
    private static final long MAX_TOTAL = 512L << 20;
    /** A file's path below the folder: a figure's folder first; small letters, digits and _, one dot before the ending. */
    private static final String NAME = "[a-z0-9_]+(/[a-z0-9_]+)*/[a-z0-9_]+\\.[a-z0-9]+";
    private static final int PIECE = 32 << 10;
    /** Pieces a tick for one game: 256 KiB a tick, five megabytes a second at most. */
    private static final int PACE = 8;

    /** What a game still gets: the hashes it asked for, and how far the first of them is sent. */
    private static final class Sending {
        final Deque<String> hashes = new ArrayDeque<>();
        byte[] bytes;
        int sent;
    }

    private static volatile List<File> files = List.of();
    private static volatile Map<String, Path> byHash = Map.of();
    private static final Map<UUID, Sending> SENDING = new HashMap<>();

    private NpcStore() {
    }

    public static Path folder() {
        return FMLPaths.GAMEDIR.get().resolve("kronwerke").resolve("npc");
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterPayloadHandlersEvent e) -> {
            var r = e.registrar("1");
            r.playToClient(Manifest.TYPE, Manifest.CODEC, (m, ctx) -> {
                if (FMLEnvironment.dist.isClient()) de.kronwerke.core.client.npc.NpcFiles.manifest(m);
            });
            r.playToClient(Data.TYPE, Data.CODEC, (d, ctx) -> {
                if (FMLEnvironment.dist.isClient()) de.kronwerke.core.client.npc.NpcFiles.data(d);
            });
            r.playToServer(Want.TYPE, Want.CODEC, (w, ctx) -> {
                if (ctx.player() instanceof ServerPlayer p) want(p, w);
            });
        });
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> scan());
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> SENDING.clear());
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, new Manifest(files));
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> SENDING.remove(e.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> pump(e.getServer()));
    }

    /** Reads the folder again and tells every game in the world what there is now. Returns the number of files. */
    public static int reload(MinecraftServer server) {
        int n = scan();
        NpcActs.forget();
        PacketDistributor.sendToAllPlayers(new Manifest(files));
        // what the villagers say, want and unlock lies in the same folder
        de.kronwerke.core.village.Village.reload(server);
        return n;
    }

    /** Reads the folders again (a scenery was captured) and tells every game, without touching the village. */
    public static int rescan() {
        int n = scan();
        PacketDistributor.sendToAllPlayers(new Manifest(files));
        return n;
    }

    /**
     * Fetches a set of the villagers' files and puts it in the folder's place, then tells the games. The fetching
     * happens beside the game; done hears, on the server's thread, how it went.
     */
    public static void pull(MinecraftServer server, String set, java.util.function.Consumer<String> done) {
        if (!set.matches("[a-z0-9][a-z0-9._-]{0,60}")) {
            done.accept("A set's name has small letters, digits, dots and dashes only");
            return;
        }
        String url = de.kronwerke.core.config.KronwerkeConfig.NPC_SOURCE.get().replace("%s", set);
        Thread t = new Thread(() -> {
            String failed;
            try {
                failed = fetch(url);
            } catch (Exception e) {
                failed = "The set could not be fetched: " + e;
            }
            String why = failed;
            server.execute(() -> {
                if (why != null) {
                    done.accept(why);
                    return;
                }
                try {
                    Path root = folder(), fresh = root.resolveSibling("npc.new"), old = root.resolveSibling("npc.old");
                    deleteTree(old);
                    if (Files.exists(root)) Files.move(root, old);
                    Files.move(fresh, root);
                    deleteTree(old);
                } catch (IOException e) {
                    done.accept("The set is fetched but could not be put in place: " + e);
                    return;
                }
                done.accept("Villagers: set " + set + " in place, " + reload(server) + " files for the games" + de.kronwerke.core.village.Village.summary());
            });
        }, "Kronwerke npc pull");
        t.setDaemon(true);
        t.start();
    }

    /** Fetches the zip and unpacks it beside the folder (npc.new). Returns what went wrong, or null. */
    private static String fetch(String url) throws Exception {
        var client = java.net.http.HttpClient.newBuilder().followRedirects(java.net.http.HttpClient.Redirect.NORMAL).connectTimeout(java.time.Duration.ofSeconds(20)).build();
        var response = client.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(url)).timeout(java.time.Duration.ofSeconds(300)).build(),
                java.net.http.HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() != 200) {
            response.body().close();
            return "The set could not be fetched: HTTP " + response.statusCode() + " for " + url;
        }
        Path fresh = folder().resolveSibling("npc.new");
        deleteTree(fresh);
        Files.createDirectories(fresh);
        int n = 0;
        long total = 0;
        try (var zip = new java.util.zip.ZipInputStream(response.body())) {
            for (java.util.zip.ZipEntry e; (e = zip.getNextEntry()) != null; ) {
                if (e.isDirectory()) continue;
                String name = e.getName().startsWith("npc/") ? e.getName().substring(4) : e.getName();
                if (!name.matches(NAME)) continue;                  // scan() would leave it out as well
                Path out = fresh.resolve(name);
                Files.createDirectories(out.getParent());
                byte[] data = zip.readNBytes(MAX_SIZE + 1);
                total += data.length;
                if (data.length > MAX_SIZE || total > MAX_TOTAL) return "The set is too large (a file over " + MAX_SIZE + " or all over " + MAX_TOTAL + " bytes)";
                Files.write(out, data);
                n++;
            }
        }
        return n == 0 ? "The set holds no file of a villager" : null;
    }

    private static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path p : (Iterable<Path>) walk.sorted(Comparator.reverseOrder())::iterator) Files.delete(p);
        }
    }

    /** What the server itself reads of a villager (acts.json); null if it is not there. */
    static byte[] read(String kind, String name) {
        if (!kind.matches("[a-z0-9_]+")) return null;
        Path p = folder().resolve(kind).resolve(name);
        try {
            return Files.isRegularFile(p) ? Files.readAllBytes(p) : null;
        } catch (IOException e) {
            KronwerkeCore.LOGGER.warn("npc: cannot read {}", p, e);
            return null;
        }
    }

    /**
     * What the server reads itself and no game is sent: a villager's conversation and quests (a game is told what
     * to show, line by line), what the figure does by itself, a research tree, and the folder of what belongs to no
     * single villager.
     */
    static boolean serverOnly(String path) {
        return path.startsWith(de.kronwerke.core.village.Village.SHARED + "/") || path.endsWith("/talk.json") || path.endsWith("/quests.json") || path.endsWith("/acts.json")
                || path.endsWith("/research.json");
    }

    private static synchronized int scan() {
        Path root = folder();
        List<File> found = new ArrayList<>();
        Map<String, Path> hashes = new HashMap<>();
        if (Files.isDirectory(root)) {
            try (Stream<Path> walk = Files.walk(root, 4)) {
                MessageDigest sha = MessageDigest.getInstance("SHA-1");
                for (Path p : (Iterable<Path>) walk.filter(Files::isRegularFile)::iterator) {
                    String path = root.relativize(p).toString().replace('\\', '/');
                    // lower case, no dots but the one before the ending: nothing that could mean another folder on any system
                    if (!path.matches(NAME)) {
                        KronwerkeCore.LOGGER.warn("npc: {} is left out: only small letters, digits and _ in names", path);
                        continue;
                    }
                    if (serverOnly(path)) continue;
                    long size = Files.size(p);
                    if (size > MAX_SIZE) {
                        KronwerkeCore.LOGGER.warn("npc: {} is left out: {} bytes, more than {}", path, size, MAX_SIZE);
                        continue;
                    }
                    String hash = HexFormat.of().formatHex(sha.digest(Files.readAllBytes(p)));
                    found.add(new File(path, hash, (int) size));
                    hashes.put(hash, p);
                }
            } catch (Exception e) {
                KronwerkeCore.LOGGER.warn("npc: cannot read {}", root, e);
            }
        }
        // the landscapes outside the hunt's train windows go the same way (event/EventScenery): event_scenery/<id>.nbt
        Path scenery = de.kronwerke.core.event.EventMode.DIR.resolve("scenery");
        if (Files.isDirectory(scenery)) {
            try (Stream<Path> list = Files.list(scenery)) {
                MessageDigest sha = MessageDigest.getInstance("SHA-1");
                for (Path p : (Iterable<Path>) list.filter(Files::isRegularFile)::iterator) {
                    String path = "event_scenery/" + p.getFileName();
                    if (!path.matches(NAME) || !path.endsWith(".nbt") || Files.size(p) > MAX_SIZE) continue;
                    String hash = HexFormat.of().formatHex(sha.digest(Files.readAllBytes(p)));
                    found.add(new File(path, hash, (int) Files.size(p)));
                    hashes.put(hash, p);
                }
            } catch (Exception e) {
                KronwerkeCore.LOGGER.warn("npc: cannot read {}", scenery, e);
            }
        }
        // what a figure needs to be seen first, the voices after it
        found.sort(Comparator.comparing((File f) -> f.path().contains("/voice/")).thenComparing(File::path));
        if (found.size() > MAX_FILES) found = new ArrayList<>(found.subList(0, MAX_FILES));
        files = List.copyOf(found);
        byHash = Map.copyOf(hashes);
        long bytes = 0;
        for (File f : found) bytes += f.size();
        KronwerkeCore.LOGGER.info("npc: {} files, {} KiB in {}", found.size(), bytes / 1024, root);
        return found.size();
    }

    private static void want(ServerPlayer player, Want want) {
        Sending s = SENDING.computeIfAbsent(player.getUUID(), id -> new Sending());
        Map<String, Path> known = byHash;
        for (String hash : want.hashes()) if (known.containsKey(hash) && !s.hashes.contains(hash)) s.hashes.add(hash);
    }

    private static void pump(MinecraftServer server) {
        if (SENDING.isEmpty()) return;
        var games = SENDING.entrySet().iterator();
        while (games.hasNext()) {
            var game = games.next();
            ServerPlayer player = server.getPlayerList().getPlayer(game.getKey());
            Sending s = game.getValue();
            if (player == null || s.hashes.isEmpty()) {
                games.remove();
                continue;
            }
            for (int piece = 0; piece < PACE && !s.hashes.isEmpty(); piece++) {
                String hash = s.hashes.peek();
                if (s.bytes == null) {
                    Path p = byHash.get(hash);
                    try {
                        s.bytes = p == null ? null : Files.readAllBytes(p);
                    } catch (IOException e) {
                        s.bytes = null;
                    }
                    s.sent = 0;
                    if (s.bytes == null) {              // changed or gone since the list: the next list names it anew
                        s.hashes.poll();
                        continue;
                    }
                }
                int n = Math.min(PIECE, s.bytes.length - s.sent);
                byte[] part = new byte[n];
                System.arraycopy(s.bytes, s.sent, part, 0, n);
                PacketDistributor.sendToPlayer(player, new Data(hash, s.sent, s.bytes.length, part));
                s.sent += n;
                if (s.sent >= s.bytes.length) {
                    s.hashes.poll();
                    s.bytes = null;
                }
            }
        }
    }
}
