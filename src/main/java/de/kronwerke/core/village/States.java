package de.kronwerke.core.village;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.link.Role;
import de.kronwerke.core.village.logic.PlayerState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Where a player's state of the village is kept: one JSON file per player in the world's
 * folder (kronwerke/village/&lt;uuid&gt;.json), read when the player comes and written with the
 * player's own file. docs/VILLAGE.md says why it is a file of its own.
 *
 * It goes where the player goes: Travel packs it into the same messages as the advancements
 * (a move, a side world's checkpoint, the way home), and the server that gets it writes it
 * before the player is in.
 *
 * A state belongs to a season. When the season's number is higher than the state's, the
 * file is put aside and the player starts empty.
 */
public final class States {
    private static final Map<UUID, PlayerState> ONLINE = new HashMap<>();
    private static final Set<UUID> UNSAVED = new HashSet<>();
    /** A side world: main's season number as it last said, -1 while it has not. */
    private static volatile int remoteSeason = -1;

    private States() {
    }

    static Path folder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("kronwerke").resolve("village");
    }

    private static Path file(MinecraftServer server, UUID id) {
        return folder(server).resolve(id + ".json");
    }

    /** The running season's number, or -1 where it is not known (a side world before main spoke, a world without a season). */
    static int season() {
        if (!Role.main()) return remoteSeason;
        try {
            return de.kronwerke.core.season.Season.available() ? de.kronwerke.core.season.Season.get().number() : -1;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    /** A side world: main said which season runs. */
    public static void remoteSeason(int number) {
        remoteSeason = number;
    }

    /** The state of a player who is on this server. */
    public static PlayerState of(ServerPlayer p) {
        return ONLINE.computeIfAbsent(p.getUUID(), id -> {
            PlayerState s = read(p.server, id);
            return s == null ? fresh() : s;
        });
    }

    /** The state of a player who is not on this server, from the file; a new one if there is none. */
    public static PlayerState offline(MinecraftServer server, UUID id) {
        PlayerState s = read(server, id);
        return s == null ? fresh() : s;
    }

    /** Writes the state of a player who is not on this server. */
    public static void writeOffline(MinecraftServer server, UUID id, PlayerState s) {
        write(server, id, s.toJson().toString());
    }

    private static PlayerState fresh() {
        PlayerState s = new PlayerState();
        s.season = season();
        return s;
    }

    private static PlayerState read(MinecraftServer server, UUID id) {
        Path f = file(server, id);
        if (!Files.isRegularFile(f)) return null;
        try {
            return PlayerState.fromJson(JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8)).getAsJsonObject());
        } catch (Exception e) {
            // never start a player empty over a file that is there: it is kept under another name for a look
            KronwerkeCore.LOGGER.error("village: the state of {} does not read and is put aside: {}", id, e.toString());
            try {
                Files.move(f, f.resolveSibling(id + ".broken-" + System.currentTimeMillis() + ".json"));
            } catch (IOException ex) {
                KronwerkeCore.LOGGER.error("village: and could not be put aside: {}", ex.toString());
            }
            return null;
        }
    }

    private static void write(MinecraftServer server, UUID id, String json) {
        try {
            Path f = file(server, id);
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(id + ".kwtmp");
            Files.writeString(tmp, json, StandardCharsets.UTF_8);
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            KronwerkeCore.LOGGER.error("village: the state of {} could not be written: {}", id, e.toString());
        }
    }

    /** Something of the player's state changed: it is written with the next save and the game is told what it shows. */
    public static void changed(ServerPlayer p) {
        UNSAVED.add(p.getUUID());
        Quests.show(p);
    }

    /** Something changed that no game shows (a chunk seen that no task counts). */
    static void touched(ServerPlayer p) {
        UNSAVED.add(p.getUUID());
    }

    static void save(ServerPlayer p) {
        if (!UNSAVED.remove(p.getUUID())) return;
        PlayerState s = ONLINE.get(p.getUUID());
        if (s != null) write(p.server, p.getUUID(), s.toJson().toString());
    }

    static void saveAll(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) save(p);
    }

    static void left(ServerPlayer p) {
        save(p);
        ONLINE.remove(p.getUUID());
    }

    static void stopped() {
        ONLINE.clear();
        UNSAVED.clear();
    }

    /**
     * The season went on without this state: it is put aside as &lt;uuid&gt;.season&lt;n&gt;.json and the player starts
     * empty. A state made before any season was known takes the running one's number. Returns the state to go on with.
     */
    static PlayerState season(ServerPlayer p) {
        PlayerState s = of(p);
        int now = season();
        if (now < 0 || s.season == now) return s;
        if (s.season < 0 || s.season > now) {
            s.season = now;
            touched(p);
            return s;
        }
        KronwerkeCore.LOGGER.info("village: {} starts season {} empty; the state of season {} is put aside", p.getGameProfile().getName(), now, s.season);
        return reset(p, "season" + s.season);
    }

    /** Keeps a state beside the player's file as &lt;uuid&gt;.&lt;name&gt;.json. */
    static void keep(MinecraftServer server, UUID id, PlayerState old, String name) {
        try {
            Path f = folder(server).resolve(id + "." + name + ".json");
            Files.createDirectories(f.getParent());
            Files.writeString(f, old.toJson().toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            KronwerkeCore.LOGGER.error("village: the old state of {} could not be kept: {}", id, e.toString());
        }
    }

    /** Puts the player's state aside under a name and starts an empty one. */
    static PlayerState reset(ServerPlayer p, String name) {
        PlayerState old = of(p);
        if (!old.empty()) keep(p.server, p.getUUID(), old, name);
        Quests.takeBuffs(p, old);
        PlayerState s = fresh();
        ONLINE.put(p.getUUID(), s);
        UNSAVED.add(p.getUUID());
        save(p);
        return s;
    }

    // ---- from server to server ----

    /** Goes along with a player who moves, or home with a checkpoint: the state as it is now. */
    public static void pack(ServerPlayer p, JsonObject data) {
        PlayerState s = ONLINE.get(p.getUUID());
        if (s == null) s = read(p.server, p.getUUID());
        if (s != null) data.addProperty("village", s.toJson().toString());
    }

    /** A player's state came from another server: it is this server's from now on. */
    public static void received(MinecraftServer server, UUID id, JsonObject data) {
        if (!data.has("village") || ONLINE.containsKey(id)) return;
        try {
            String json = data.get("village").getAsString();
            JsonParser.parseString(json).getAsJsonObject();
            write(server, id, json);
        } catch (RuntimeException e) {
            KronwerkeCore.LOGGER.warn("village: the state of {} that came from another server does not read: {}", id, e.toString());
        }
    }
}
