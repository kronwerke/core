package de.kronwerke.core.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import de.kronwerke.core.village.logic.Cond;
import de.kronwerke.core.village.logic.PlayerState;
import de.kronwerke.core.village.logic.QuestDef;
import de.kronwerke.core.village.logic.TalkDef;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Plays a villager's questline from npc/ through its conversation, stage by stage, the way the
 * server runs it: the first start entry that holds opens, a choice is offered only when its
 * condition holds, quests are started, handed in and finished only through the effects of the
 * talk. The player does every task at once. At the end of each stage every quest the stage
 * allows must be done, and the villager must then say what comes next instead of greeting the
 * player as a stranger or offering nothing.
 */
class QuestlinePlaythroughTest {
    private static final Path NPC = Path.of("npc");

    /** A player as the conditions and tasks see one. */
    static final class Player implements Cond.Facts, QuestDef.Live {
        final PlayerState state = new PlayerState();
        final Map<String, QuestDef> quests;
        final Map<String, Integer> carried = new HashMap<>();
        final Map<String, Integer> seen = new HashMap<>();
        int stage = 1;

        Player(Map<String, QuestDef> quests) {
            this.quests = quests;
        }

        @Override
        public boolean done(String quest) {
            return state.done(quest);
        }

        @Override
        public boolean active(String quest) {
            return state.active(quest);
        }

        @Override
        public boolean ready(String quest) {
            QuestDef def = quests.get(quest);
            return def != null && def.ready(state.quests.get(quest), this);
        }

        @Override
        public boolean available(String quest) {
            QuestDef def = quests.get(quest);
            return def != null && !state.quests.containsKey(quest) && Cond.holds(def.requires(), this);
        }

        @Override
        public boolean unlock(String name) {
            return state.unlocks.contains(name);
        }

        @Override
        public int stage() {
            return stage;
        }

        @Override
        public int carried(String item) {
            return carried.getOrDefault(item, 0);
        }

        @Override
        public boolean flag(String name) {
            return state.flags.contains(name);
        }

        @Override
        public long counter(String name) {
            return state.counter(name);
        }

        @Override
        public long points(String name) {
            return state.points(name);
        }

        @Override
        public boolean knows(String kind) {
            return state.known.contains(kind);
        }

        @Override
        public int seen(String dimension) {
            return seen.getOrDefault(dimension, 0);
        }

        /** Does what every running quest asks: things in the bag, places seen, chunks walked. */
        void work() {
            for (Map.Entry<String, PlayerState.Quest> e : state.quests.entrySet()) {
                QuestDef def = quests.get(e.getKey());
                if (def == null || !PlayerState.ACTIVE.equals(e.getValue().state)) continue;
                for (QuestDef.Task t : def.tasks()) {
                    switch (t.type()) {
                        case "give", "have" -> carried.merge(t.str("item"), (int) t.count(), Math::max);
                        case "explore" -> seen.merge(t.str("dimension"), (int) t.count(), Math::max);
                        case "visit", "kill", "craft", "talk" -> QuestDef.add(t, e.getValue(), t.count());
                        default -> {
                        }
                    }
                }
            }
        }

        /** What the effect would do on the server (Quests.start, handIn, finish). Returns whether anything changed. */
        boolean effect(JsonObject fx) {
            String key = fx.keySet().iterator().next();
            String id = fx.get(key).isJsonPrimitive() ? fx.get(key).getAsString() : "";
            QuestDef def = quests.get(id);
            switch (key) {
                case "start" -> {
                    if (!available(id)) return false;
                    state.quests.put(id, def.begin(this, 0));
                    return true;
                }
                case "hand_in" -> {
                    PlayerState.Quest q = state.quests.get(id);
                    if (q == null || !PlayerState.ACTIVE.equals(q.state)) return false;
                    boolean any = false;
                    for (QuestDef.Task t : def.tasks()) {
                        if (!t.type().equals("give")) continue;
                        int have = carried.getOrDefault(t.str("item"), 0);
                        long took = QuestDef.add(t, q, have);
                        carried.put(t.str("item"), (int) (have - took));
                        any |= took > 0;
                    }
                    return any;
                }
                case "finish" -> {
                    if (!ready(id)) return false;
                    state.quests.get(id).state = PlayerState.DONE;
                    for (JsonObject r : def.rewards()) if (r.has("unlock")) state.unlocks.add(r.get("unlock").getAsString());
                    return true;
                }
                default -> {
                    return false;
                }
            }
        }
    }

    private static JsonObject read(Path file) throws IOException {
        return JsonParser.parseString(Files.readString(file)).getAsJsonObject();
    }

    /** One conversation: the nodes shown, in order. The player takes a quest, hands in, asks what is next; otherwise leaves. */
    private static List<String> talk(TalkDef talk, Player p, boolean[] changed) {
        List<String> shown = new ArrayList<>();
        String node = null;
        for (TalkDef.Start s : talk.start()) {
            if (Cond.holds(s.cond(), p)) {
                node = s.go();
                break;
            }
        }
        while (node != null && shown.size() < 40) {
            TalkDef.Node n = talk.nodes().get(node);
            shown.add(node);
            for (JsonObject fx : n.effects()) changed[0] |= p.effect(fx);
            List<TalkDef.Choice> offered = new ArrayList<>();
            for (TalkDef.Choice c : n.choices()) if (Cond.holds(c.cond(), p)) offered.add(c);
            if (offered.isEmpty()) {
                node = n.next().isEmpty() ? null : n.next();
                continue;
            }
            TalkDef.Choice pick = null;
            for (String want : new String[] {"start", "hand_in"}) {
                for (TalkDef.Choice c : offered) if (pick == null && c.effects().stream().anyMatch(fx -> fx.has(want))) pick = c;
            }
            for (TalkDef.Choice c : offered) {
                if (pick == null && !c.journal() && (c.go().endsWith("_done") || c.go().endsWith("_offer"))) pick = c;
            }
            if (pick == null) return shown;
            for (JsonObject fx : pick.effects()) changed[0] |= p.effect(fx);
            node = pick.journal() || pick.go().isEmpty() ? null : pick.go();
        }
        return shown;
    }

    @ParameterizedTest
    @ValueSource(strings = {"innkeeper", "gardener", "cartographer"})
    void theLineCanBePlayedToItsEnd(String kind) throws IOException {
        Path dir = NPC.resolve(kind);
        Map<String, QuestDef> quests = new LinkedHashMap<>();
        int place = 0;
        for (Map.Entry<String, JsonElement> e : read(dir.resolve("quests.json")).getAsJsonObject("quests").entrySet()) {
            QuestDef def = QuestDef.parse(kind, e.getKey(), e.getValue().getAsJsonObject(), place++);
            quests.put(def.id(), def);
        }
        TalkDef talk = TalkDef.parse(kind, read(dir.resolve("talk.json")));
        Player p = new Player(quests);
        List<String> story = new ArrayList<>();
        for (int stage = 1; stage <= 5; stage++) {
            p.stage = stage;
            List<String> last = List.of();
            for (int round = 0; round < 60; round++) {
                boolean[] changed = {false};
                last = talk(talk, p, changed);
                story.addAll(last);
                p.work();
                if (!changed[0]) break;
                if (round == 59) fail(kind + ": stage " + stage + " never settles: " + last);
            }
            for (QuestDef def : quests.values()) {
                JsonElement req = def.requires();
                int needs = req != null && req.isJsonObject() && req.getAsJsonObject().has("stage") ? req.getAsJsonObject().get("stage").getAsInt() : 1;
                if (needs <= stage) assertTrue(p.state.done(def.id()), kind + ": " + def.id() + " is not done at stage " + stage + " (" + last + ")");
            }
            // with nothing left to do now, the villager says when to come back, or that the line is over
            String opened = last.isEmpty() ? "" : last.get(0);
            assertTrue(opened.startsWith("gap_") || opened.equals("after"), kind + ": at the end of stage " + stage + " the talk opens with " + opened);
        }
        for (QuestDef def : quests.values()) assertTrue(p.state.done(def.id()), def.id());
        for (String node : talk.nodes().keySet()) {
            if (node.endsWith("_wait") || node.equals("about")) continue;      // shown when the player comes back early, or asks
            assertTrue(story.contains(node), kind + ": the node " + node + " was never shown on the way");
        }
        assertEquals("after", story.get(story.size() - 1));
    }
}
