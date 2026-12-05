package de.kronwerke.core.village;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.npc.NpcStore;
import de.kronwerke.core.village.logic.Clock;
import de.kronwerke.core.village.logic.LockRule;
import de.kronwerke.core.village.logic.QuestDef;
import de.kronwerke.core.village.logic.TalkDef;
import de.kronwerke.core.village.logic.Texts;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The village's data as the server has it: every villager's conversation and quests, the
 * locks and the settings, read from kronwerke/npc (docs/VILLAGE.md). It is read at the
 * server's start and again on "/kwnpc reload"; a file that does not read is left out and
 * named in the log and to whoever reloaded, and the rest goes on.
 */
public final class Village {
    /** The folder beside the figures' that holds what belongs to no single villager. */
    public static final String SHARED = "village";

    /** Everything read in one go; swapped as a whole, so nobody sees half of a reload. */
    public record Data(Map<String, TalkDef> talks, Map<String, QuestDef> quests, Map<String, List<QuestDef>> byKind, List<LockRule> locks, Map<String, JsonElement> names,
            Map<String, String> lines, Map<String, JsonElement> pointNames, Map<String, JsonObject> unlocks, Clock clock, int exploreRadius, double reach, List<String> problems) {
        static final Data EMPTY = new Data(Map.of(), Map.of(), Map.of(), List.of(), Map.of(), Map.of(), Map.of(), Map.of(), Clock.DEFAULT, 3, 8, List.of());

        /** What a villager is called, in the language. */
        public String name(String kind, String lang) {
            String n = Texts.pick(names.get(kind), lang);
            return n.isEmpty() ? kind : n;
        }

        /** The German text of a recorded line, or the empty string. */
        public String line(String kind, String line) {
            return lines.getOrDefault(kind + "/" + line, "");
        }

        /** What a kind of points is called, in the language. */
        public String pointName(String name, String lang) {
            String n = Texts.pick(pointNames.get(name), lang);
            return n.isEmpty() ? name : n;
        }

        /** The first lock an unlock lifts: it says what the unlock is called. */
        public LockRule lockOf(String unlock) {
            for (LockRule r : locks) if (r.unlock().equals(unlock)) return r;
            return null;
        }

        /** What an unlock is called, in the language: its lock's name, or the name a villager's quests.json gives it; the unlock itself if neither. */
        public String unlockName(String unlock, String lang) {
            LockRule r = lockOf(unlock);
            String n = r == null ? "" : Texts.pick(r.name(), lang);
            if (n.isEmpty() && unlocks.get(unlock) != null) n = Texts.pick(unlocks.get(unlock).get("name"), lang);
            return n.isEmpty() ? unlock : n;
        }

        /** Every unlock the data knows: those that lift a lock and those a villager names (cosmetics, titles). */
        public java.util.Set<String> knownUnlocks() {
            java.util.Set<String> all = new java.util.TreeSet<>(unlocks.keySet());
            for (LockRule r : locks) all.add(r.unlock());
            return all;
        }
    }

    /** The bus topic on which a server tells the others to read or fetch the data again. */
    public static final String TOPIC = "kw.village";

    private static volatile Data data = Data.EMPTY;

    private Village() {
    }

    /** Hooks the village into the server: its packets, the data's first reading, and everything that counts for a quest. */
    public static void register(IEventBus modBus) {
        modBus.addListener(VillageNet::register);
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> {
            load();
            Unlocks.rebuild(e.getServer());
        });
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> States.saveAll(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> States.stopped());
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent e) -> Unlocks.tagsChanged());
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || !real(p)) return;
            States.season(p);
            Unlocks.sync(p);
            Quests.joined(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || !real(p)) return;
            Talks.left(p);
            Quests.left(p);
            States.left(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerRespawnEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && real(p)) Quests.buffs(p);
        });
        // written with the player's own file, so what was handed over and what is still carried are from one moment
        NeoForge.EVENT_BUS.addListener((PlayerEvent.SaveToFile e) -> {
            if (e.getEntity() instanceof ServerPlayer p && real(p)) States.save(p);
        });
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Post e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || p.tickCount % 20 != 0 || !real(p)) return;
            Quests.second(p);
            if (p.tickCount % 200 == 0) Quests.buffs(p);
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            MinecraftServer server = e.getServer();
            Talks.tick(server);
            if (server.getTickCount() % 20 == 3) Quests.flush(server);
            if (server.getTickCount() % 100 == 7) {
                for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                    if (!real(p)) continue;
                    var before = States.of(p);
                    if (States.season(p) != before) {           // a new season began while the player was on
                        Unlocks.sync(p);
                        Quests.joined(p);
                    }
                    States.save(p);
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent e) -> {
            if (e.getSource().getEntity() instanceof ServerPlayer p && real(p)) Quests.killed(p, e.getEntity().getType());
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.ItemCraftedEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && real(p)) Quests.crafted(p, e.getCrafting());
        });
        NeoForge.EVENT_BUS.addListener((PlayerEvent.ItemSmeltedEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p && real(p)) Quests.crafted(p, e.getSmelting());
        });
    }

    /** A player with a game behind it: not a machine's stand-in. */
    private static boolean real(ServerPlayer p) {
        return !(p instanceof net.neoforged.neoforge.common.util.FakePlayer) && p.connection != null;
    }

    /** Tells the other servers of the network to read the data again, or to fetch a set, as this one just did. */
    public static void tellOthers(String op, String set) {
        JsonObject d = new JsonObject();
        d.addProperty("op", op);
        d.addProperty("set", set);
        de.kronwerke.core.link.NetworkSync.send("*", TOPIC, d, null);
    }

    /** Another server read its data again or fetched a set: this one does the same, so they all have the same. */
    public static void onMessage(MinecraftServer server, JsonObject d) {
        String op = d.has("op") ? d.get("op").getAsString() : "";
        if (op.equals("reload")) {
            KronwerkeCore.LOGGER.info("village: another server read its data again; so does this one ({} files for the games{})", NpcStore.reload(server), summary());
        } else if (op.equals("pull") && d.has("set")) {
            NpcStore.pull(server, d.get("set").getAsString(), said -> KronwerkeCore.LOGGER.info("village: {}", said));
        }
    }

    /** ", 2 conversations, 5 quests, 3 locks" and how many things were wrong, for the answer to a reload. */
    public static String summary() {
        Data d = data;
        return ", " + d.talks().size() + " conversations, " + d.quests().size() + " quests, " + d.locks().size() + " locks"
                + (d.problems().isEmpty() ? "" : ", " + d.problems().size() + " problems (see the log)");
    }

    public static Data data() {
        return data;
    }

    /** Reads the folder again. Returns what was found wrong; the data that reads is in use from now on. */
    public static List<String> load() {
        Data read = read(NpcStore.folder());
        data = read;
        for (String p : read.problems()) KronwerkeCore.LOGGER.warn("village: {}", p);
        KronwerkeCore.LOGGER.info("village: {} conversations, {} quests, {} locks", read.talks().size(), read.quests().size(), read.locks().size());
        return read.problems();
    }

    /** After the files changed: everything is read again and every game in the world is told. */
    public static List<String> reload(MinecraftServer server) {
        List<String> problems = load();
        Talks.closeAll(server);
        Unlocks.rebuild(server);
        Quests.reloaded(server);
        return problems;
    }

    static Data read(Path root) {
        Map<String, TalkDef> talks = new LinkedHashMap<>();
        Map<String, QuestDef> quests = new LinkedHashMap<>();
        Map<String, List<QuestDef>> byKind = new LinkedHashMap<>();
        List<LockRule> locks = new ArrayList<>();
        Map<String, JsonElement> names = new HashMap<>(), pointNames = new HashMap<>();
        Map<String, JsonObject> unlocks = new LinkedHashMap<>();
        Clock clock = Clock.DEFAULT;
        Map<String, String> lines = new HashMap<>();
        List<String> problems = new ArrayList<>();
        int radius = 3;
        double reach = 8;
        if (!Files.isDirectory(root)) return Data.EMPTY;
        List<Path> kinds = new ArrayList<>();
        try (Stream<Path> list = Files.list(root)) {
            list.filter(Files::isDirectory).sorted(Comparator.comparing(p -> p.getFileName().toString())).forEach(kinds::add);
        } catch (Exception e) {
            problems.add("cannot list " + root + ": " + e);
        }
        for (Path dir : kinds) {
            String kind = dir.getFileName().toString();
            if (kind.equals(SHARED) || !kind.matches("[a-z0-9_]+")) continue;
            JsonObject spoken = object(dir.resolve("lines.json"), problems);
            if (spoken != null) {
                if (spoken.has("name")) names.put(kind, spoken.get("name"));
                if (spoken.get("lines") instanceof JsonObject ls) {
                    for (Map.Entry<String, JsonElement> e : ls.entrySet()) {
                        if (e.getValue() instanceof JsonObject l && l.has("text")) lines.put(kind + "/" + e.getKey(), l.get("text").getAsString());
                    }
                }
            }
            JsonObject talk = object(dir.resolve("talk.json"), problems);
            if (talk != null) {
                try {
                    TalkDef def = TalkDef.parse(kind, talk);
                    talks.put(kind, def);
                    if (def.name() != null) names.put(kind, def.name());
                } catch (RuntimeException e) {
                    problems.add(kind + "/talk.json is left out: " + e.getMessage());
                }
            }
            JsonObject qs = object(dir.resolve("quests.json"), problems);
            if (qs != null && qs.get("quests") instanceof JsonObject all) {
                int place = 0;
                for (Map.Entry<String, JsonElement> e : all.entrySet()) {
                    try {
                        if (!e.getKey().matches("[a-z0-9_]+")) throw new IllegalArgumentException(kind + "/" + e.getKey() + ": a quest's name has small letters, digits and _ only");
                        QuestDef def = QuestDef.parse(kind, e.getKey(), e.getValue().getAsJsonObject(), place++);
                        quests.put(def.id(), def);
                        byKind.computeIfAbsent(kind, k -> new ArrayList<>()).add(def);
                    } catch (RuntimeException ex) {
                        problems.add("quest left out: " + ex.getMessage());
                    }
                }
            }
            // unlocks that lift no lock but are given all the same (a cosmetic, a title): what they are called
            if (qs != null && qs.get("unlocks") instanceof JsonObject declared) {
                for (Map.Entry<String, JsonElement> e : declared.entrySet()) {
                    if (!(e.getValue() instanceof JsonObject u) || !u.has("name")) {
                        problems.add(kind + "/quests.json: the unlock " + e.getKey() + " has no name");
                        continue;
                    }
                    JsonObject copy = u.deepCopy();
                    copy.addProperty("from", kind);
                    if (unlocks.putIfAbsent(e.getKey(), copy) != null) problems.add(kind + "/quests.json: the unlock " + e.getKey() + " is named by another villager already");
                }
            }
        }
        byKind.values().forEach(l -> l.sort(Comparator.comparingInt(QuestDef::order)));
        JsonObject lockFile = object(root.resolve(SHARED).resolve("locks.json"), problems);
        if (lockFile != null && lockFile.get("locks") instanceof JsonArray a) {
            for (int i = 0; i < a.size(); i++) {
                try {
                    locks.add(LockRule.parse(a.get(i).getAsJsonObject(), i));
                } catch (RuntimeException e) {
                    problems.add("lock left out: " + e.getMessage());
                }
            }
        }
        JsonObject settings = object(root.resolve(SHARED).resolve("village.json"), problems);
        if (settings != null) {
            try {
                if (settings.get("explore") instanceof JsonObject ex && ex.has("radius")) radius = Math.max(0, Math.min(8, ex.get("radius").getAsInt()));
                if (settings.has("reach")) reach = Math.max(3, Math.min(32, settings.get("reach").getAsDouble()));
                if (settings.get("points") instanceof JsonObject p) p.entrySet().forEach(e -> pointNames.put(e.getKey(), e.getValue()));
                clock = Clock.parse(settings.get("calendar"));
            } catch (RuntimeException e) {
                problems.add("village/village.json: " + e.getMessage());
            }
        }
        // what leads nowhere is said, not refused: the rest of a questline still works
        for (TalkDef t : talks.values()) {
            for (TalkDef.Node n : t.nodes().values()) {
                if (!n.line().isEmpty() && !lines.containsKey(t.kind() + "/" + n.line())) problems.add(t.kind() + ": node " + n.id() + " names the line " + n.line() + ", which lines.json does not have");
                refs(t.kind() + ": node " + n.id(), n.effects(), quests, problems);
                for (TalkDef.Choice c : n.choices()) refs(t.kind() + ": a choice of node " + n.id(), c.effects(), quests, problems);
            }
        }
        return new Data(Map.copyOf(talks), quests, byKind, List.copyOf(locks), Map.copyOf(names), Map.copyOf(lines), Map.copyOf(pointNames), Map.copyOf(unlocks), clock, radius, reach,
                List.copyOf(problems));
    }

    private static void refs(String where, List<JsonObject> effects, Map<String, QuestDef> quests, List<String> problems) {
        for (JsonObject fx : effects) {
            for (String key : new String[] {"start", "hand_in", "finish"}) {
                if (fx.has(key) && !quests.containsKey(fx.get(key).getAsString())) problems.add(where + " names the quest " + fx.get(key).getAsString() + ", which does not exist");
            }
        }
    }

    private static JsonObject object(Path file, List<String> problems) {
        if (!Files.isRegularFile(file)) return null;
        try {
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception e) {
            problems.add(file.getParent().getFileName() + "/" + file.getFileName() + " does not read: " + e.getMessage());
            return null;
        }
    }
}
