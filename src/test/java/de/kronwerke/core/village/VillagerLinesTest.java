package de.kronwerke.core.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonObject;

import de.kronwerke.core.village.logic.Clock;
import de.kronwerke.core.village.logic.Cond;
import de.kronwerke.core.village.logic.PlayerState;
import de.kronwerke.core.village.logic.QuestDef;
import de.kronwerke.core.village.logic.TalkDef;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Plays the mechanic's, the scientist's and the clockmaker's lines from npc/ through their
 * conversations, read by the server's own parser: the first start entry that holds opens, a
 * choice is offered only when its condition holds, and quests are taken, handed in and
 * finished only through the talk's effects. The player does what a running quest asks at once.
 * The clockmaker is played day by day through the 2027 season, by a player who comes every day
 * and by one who comes on four days a week.
 */
class VillagerLinesTest {
    private static Village.Data data;

    @BeforeAll
    static void read() {
        data = Village.read(Path.of("npc"));
        assertEquals(List.of(), data.problems(), "the server reads npc/ without a word against it");
    }

    /** A player as the conditions and tasks see one, with a clock and the world's stage. */
    static final class Player implements Cond.Facts, QuestDef.Live {
        final PlayerState state = new PlayerState();
        final Map<String, Integer> carried = new HashMap<>();
        final Set<String> items = new HashSet<>();
        final Clock clock = Clock.DEFAULT;
        int stage = 1;
        long now = at(LocalDate.of(2027, 1, 16), 18);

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
            QuestDef def = data.quests().get(quest);
            return def != null && def.ready(state.quests.get(quest), this);
        }

        @Override
        public boolean available(String quest) {
            QuestDef def = data.quests().get(quest);
            return def != null && def.open(state.quests.get(quest), now, clock) && Cond.holds(def.requires(), this);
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
            return 0;
        }

        @Override
        public LocalDate today() {
            return clock.day(now);
        }

        @Override
        public boolean exists(String item) {
            return items.contains(item);
        }

        /** Does what every running quest asks: things in the bag, mobs, catches, visits. */
        void work() {
            for (Map.Entry<String, PlayerState.Quest> e : state.quests.entrySet()) {
                QuestDef def = data.quests().get(e.getKey());
                if (def == null || !PlayerState.ACTIVE.equals(e.getValue().state)) continue;
                for (QuestDef.Task t : def.tasks()) {
                    switch (t.type()) {
                        case "give", "have" -> carried.merge(t.str("item"), (int) t.count(), Math::max);
                        case "kill", "craft", "catch", "talk", "visit" -> QuestDef.add(t, e.getValue(), t.count());
                        default -> {
                        }
                    }
                }
            }
        }

        /** What an effect does on the server (Quests.start, handIn, finish and the rest). Returns whether anything changed. */
        boolean effect(JsonObject fx) {
            String key = fx.keySet().iterator().next();
            String id = fx.get(key).isJsonPrimitive() ? fx.get(key).getAsString() : "";
            QuestDef def = data.quests().get(id);
            switch (key) {
                case "start" -> {
                    if (!available(id)) return false;
                    PlayerState.Quest before = state.quests.get(id);
                    PlayerState.Quest run = def.begin(this, now);
                    if (before != null) run.runs = before.runs;
                    state.quests.put(id, run);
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
                    PlayerState.Quest q = state.quests.get(id);
                    q.state = PlayerState.DONE;
                    q.finished = now;
                    q.runs++;
                    for (JsonObject r : def.rewards()) {
                        int count = r.has("count") ? r.get("count").getAsInt() : 1;
                        if (r.has("unlock")) state.unlocks.add(r.get("unlock").getAsString());
                        else if (r.has("points")) state.points.merge(r.get("points").getAsString(), (long) count, Long::sum);
                        else if (r.has("counter")) state.counters.merge(r.get("counter").getAsString(), (long) count, Long::sum);
                    }
                    return true;
                }
                case "flag" -> {
                    return state.flags.add(id);
                }
                default -> {
                    return false;
                }
            }
        }
    }

    static long at(LocalDate day, int hour) {
        return day.atStartOfDay(ZoneId.of("Europe/Berlin")).plusHours(hour).toEpochSecond();
    }

    /**
     * One conversation, the nodes shown in order. The player takes what is offered, hands in what
     * is wanted and says it is done; otherwise leaves. A node the player could not get past (a
     * choice to leave only) ends it.
     */
    static List<String> talk(String kind, Player p, boolean[] changed) {
        TalkDef talk = data.talks().get(kind);
        p.state.known.add(kind);
        List<String> shown = new ArrayList<>();
        String node = null;
        for (TalkDef.Start s : talk.start()) {
            if (Cond.holds(s.cond(), p)) {
                node = s.go();
                break;
            }
        }
        Set<String> picked = new HashSet<>();
        while (node != null && shown.size() < 60) {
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
                // things are handed in once per conversation: a player does not hand in twice what is not wanted any more
                for (TalkDef.Choice c : offered) {
                    if (pick == null && c.effects().stream().anyMatch(fx -> fx.has(want)) && !picked.contains(want + ">" + c.go())) pick = c;
                }
            }
            if (pick != null && pick.effects().stream().anyMatch(fx -> fx.has("hand_in"))) picked.add("hand_in>" + pick.go());
            for (TalkDef.Choice c : offered) {
                // to a quest's end or its offer, once per conversation, so asking for "today" twice does not go round
                if (pick == null && !c.journal() && (c.go().endsWith("_done") || c.go().endsWith("_offer") || c.go().equals("more") || c.go().startsWith("studies_") || c.go().equals("bestiary")) && !picked.contains(node + ">" + c.go())) pick = c;
            }
            if (pick == null) return shown;
            picked.add(node + ">" + pick.go());
            for (JsonObject fx : pick.effects()) changed[0] |= p.effect(fx);
            node = pick.journal() || pick.go().isEmpty() ? null : pick.go();
        }
        return shown;
    }

    /** Talks and works until nothing changes any more; returns the last conversation. */
    static List<String> settle(String kind, Player p) {
        List<String> last = List.of();
        for (int round = 0; round < 80; round++) {
            boolean[] changed = {false};
            last = talk(kind, p, changed);
            p.work();
            if (!changed[0]) return last;
        }
        fail(kind + ": never settles: " + last);
        return last;
    }

    static int stageOf(String quest) {
        QuestDef def = data.quests().get(quest);
        JsonObject r = def.requires() != null && def.requires().isJsonObject() ? def.requires().getAsJsonObject() : new JsonObject();
        int s = r.has("stage") ? r.get("stage").getAsInt() : 1;
        if (r.has("done")) {
            var d = r.get("done");
            if (d.isJsonPrimitive()) s = Math.max(s, stageOf(d.getAsString()));
            else for (var e : d.getAsJsonArray()) s = Math.max(s, stageOf(e.getAsString()));
        }
        return s;
    }

    // ---- the mechanic ----

    @Test
    void theMechanicTakesAnApprenticeToMaster() {
        Player p = new Player();
        String[] waits = {"wait_stage_2", "wait_stage_3", "wait_stage_4", "master"};
        for (int stage = 1; stage <= 4; stage++) {
            p.stage = stage;
            settle("mechanic", p);
            for (QuestDef def : data.byKind().get("mechanic")) {
                if (stageOf(def.id()) <= stage) assertTrue(p.done(def.id()), def.id() + " is done in stage " + stage);
                else assertFalse(p.done(def.id()), def.id() + " waits for stage " + stageOf(def.id()));
            }
            boolean[] changed = {false};
            assertEquals(waits[stage - 1], talk("mechanic", p, changed).get(0), "with nothing to do in stage " + stage + " he says what comes next");
        }
        assertEquals(Set.of("mechanic_logistics", "mechanic_workshop", "mechanic_mining", "mechanic_remote", "mechanic_grand", "mechanic_reactors",
                "cosmetic.clockwork_wings"), p.state.unlocks);
        for (String u : p.state.unlocks) assertTrue(data.lockOf(u) != null, u + " is named in village/locks.json");
    }

    // ---- the scientist ----

    @Test
    void theScientistPaysInPointsWithAndWithoutTheJar() {
        for (boolean jar : new boolean[] {true, false}) {
            Player p = new Player();
            if (jar) p.items.add("kronwerke:specimen_jar");
            LocalDate day = LocalDate.of(2027, 1, 18);              // a Monday
            for (int stage = 1; stage <= 5; stage++) {
                p.stage = stage;
                p.now = at(day, 18);
                settle("scientist", p);
                if (stage == 2) p.state.unlocks.add("starlight");    // the sorceress opened the way meanwhile
                day = day.plusWeeks(1);
            }
            for (QuestDef def : data.byKind().get("scientist")) {
                boolean catches = def.id().startsWith("scientist/catch_");
                assertEquals(jar || !catches, p.done(def.id()), def.id() + (jar ? " with the jar" : " without the jar"));
            }
            // the line without catches 210, the catches 90, one series a stage 50
            assertEquals(jar ? 350 : 260, p.points("research"), "research points " + (jar ? "with" : "without") + " the jar");
            assertTrue(p.state.unlocks.contains("cosmetic.rift"));
            boolean[] changed = {false};
            assertEquals("lab", talk("scientist", p, changed).get(0), "after the formula he is in his lab");
        }
    }

    @Test
    void aSeriesOfMeasurementsComesBackOnMonday() {
        Player p = new Player();
        p.now = at(LocalDate.of(2027, 1, 20), 12);              // a Wednesday
        settle("scientist", p);
        assertTrue(p.done("scientist/series_1"));
        assertEquals(1, p.state.quests.get("scientist/series_1").runs);
        p.now = at(LocalDate.of(2027, 1, 24), 22);              // Sunday: still the same week
        settle("scientist", p);
        assertEquals(1, p.state.quests.get("scientist/series_1").runs);
        p.now = at(LocalDate.of(2027, 1, 25), 9);
        settle("scientist", p);
        assertEquals(2, p.state.quests.get("scientist/series_1").runs);
        p.stage = 2;
        p.now = at(LocalDate.of(2027, 2, 1), 9);
        settle("scientist", p);
        assertEquals(2, p.state.quests.get("scientist/series_1").runs, "the stage 1 series ends with stage 2");
        assertTrue(p.done("scientist/series_2"));
    }

    // ---- the clockmaker ----

    /** The season's stage on a day, as STAGES.md plans it: day 1 is 16 January. */
    static int stageOn(LocalDate day) {
        long n = day.toEpochDay() - LocalDate.of(2027, 1, 16).toEpochDay() + 1;
        return n >= 39 ? 5 : n >= 27 ? 4 : n >= 15 ? 3 : n >= 6 ? 2 : 1;
    }

    /** Plays the season through on the days the player comes; returns the day the wreath of time was given, or null. */
    static LocalDate season(Player p, Set<java.time.DayOfWeek> plays) {
        LocalDate wreath = null;
        for (LocalDate day = LocalDate.of(2027, 1, 16); day.isBefore(LocalDate.of(2027, 3, 14)); day = day.plusDays(1)) {
            if (!plays.contains(day.getDayOfWeek())) continue;
            p.stage = stageOn(day);
            p.now = at(day, 18);
            settle("clockmaker", p);
            p.now = at(day, 22);                                 // and once more in the evening
            settle("clockmaker", p);
            if (wreath == null && p.state.unlocks.contains("cosmetic.time_wreath")) wreath = day;
        }
        return wreath;
    }

    @Test
    void theClockmakerEveryDayOfTheSeason() {
        Player p = new Player();
        LocalDate wreath = season(p, Set.of(java.time.DayOfWeek.values()));
        // the season has 57 days from 16 January to 13 March; the first day brings the clock
        assertEquals(57, p.counter("clockmaker_days"), "a day's work every day");
        for (String d : new String[] {"monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"}) {
            assertTrue(p.state.quests.get("clockmaker/" + d).runs >= 8, d + " came back every week");
        }
        assertTrue(p.counter("clockmaker_weeks") >= 8, "a week's work every week: " + p.counter("clockmaker_weeks"));
        for (String e : new String[] {"first_day", "winter_end", "candlemas", "carnival", "valentine", "early_spring"}) {
            assertTrue(p.done("clockmaker/" + e), "the feast day " + e);
        }
        assertEquals(LocalDate.of(2027, 2, 11), wreath, "the wreath on the first day of stage 4");
        for (String t : new String[] {"title.punctual", "title.clockwork", "title.in_time", "title.timeless", "title.from_day_one", "title.winterproof",
                "title.ray_of_light", "title.helau", "title.sweetheart", "title.first_bloom", "cosmetic.hourglass"}) {
            assertTrue(p.state.unlocks.contains(t), t);
            assertTrue(data.lockOf(t) != null && data.lockOf(t).feature(), t + " is a feature of village/locks.json");
        }
    }

    @Test
    void theClockmakerOnThreeDaysAWeek() {
        Player p = new Player();
        LocalDate wreath = season(p, Set.of(java.time.DayOfWeek.MONDAY, java.time.DayOfWeek.WEDNESDAY, java.time.DayOfWeek.SATURDAY));
        assertTrue(wreath != null, "three days a week are enough for the wreath: " + p.state.counters);
        assertTrue(wreath.isBefore(LocalDate.of(2027, 3, 6)), "a season of seven weeks is long enough: " + wreath);
    }
}
