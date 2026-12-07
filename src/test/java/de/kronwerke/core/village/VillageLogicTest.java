package de.kronwerke.core.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import de.kronwerke.core.village.logic.Cond;
import de.kronwerke.core.village.logic.Fighters;
import de.kronwerke.core.village.logic.LockRule;
import de.kronwerke.core.village.logic.PlayerState;
import de.kronwerke.core.village.logic.QuestDef;
import de.kronwerke.core.village.logic.Seen;
import de.kronwerke.core.village.logic.TalkDef;
import de.kronwerke.core.village.logic.Texts;
import org.junit.jupiter.api.Test;

/**
 * The rules of the village that need no game: conditions, the arithmetic of tasks, what a
 * lock catches, and that a player's state comes back from its file as it went in.
 */
class VillageLogicTest {
    /** A player as the conditions and tasks see one, set by hand. */
    static final class Player implements Cond.Facts, QuestDef.Live {
        final PlayerState state = new PlayerState();
        final Map<String, QuestDef> quests = new HashMap<>();
        final Map<String, Integer> carried = new HashMap<>();
        int stage = 1;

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
            return state.seen(dimension);
        }
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text.replace('\'', '"')).getAsJsonObject();
    }

    private static JsonElement cond(String text) {
        return json(text);
    }

    private static QuestDef quest(Player p, String name, String text) {
        QuestDef def = QuestDef.parse("sorceress", name, json(text), 0);
        p.quests.put(def.id(), def);
        return def;
    }

    // ---- conditions ----

    @Test
    void noConditionHolds() {
        assertTrue(Cond.holds(null, new Player()));
        assertTrue(Cond.holds(new JsonObject(), new Player()));
    }

    @Test
    void everyKeyMustHold() {
        Player p = new Player();
        p.state.unlocks.add("starlight");
        assertTrue(Cond.holds(cond("{'unlock': 'starlight', 'stage': 1}"), p));
        assertFalse(Cond.holds(cond("{'unlock': 'starlight', 'stage': 2}"), p));
        p.stage = 3;
        assertTrue(Cond.holds(cond("{'unlock': 'starlight', 'stage': 2}"), p));
    }

    @Test
    void listsNotAnyAll() {
        Player p = new Player();
        p.state.flags.add("a");
        assertFalse(Cond.holds(cond("{'flag': ['a', 'b']}"), p));
        assertTrue(Cond.holds(cond("{'any': [{'flag': 'b'}, {'flag': 'a'}]}"), p));
        assertFalse(Cond.holds(cond("{'all': [{'flag': 'b'}, {'flag': 'a'}]}"), p));
        assertTrue(Cond.holds(cond("{'not': {'flag': 'b'}}"), p));
        assertFalse(Cond.holds(cond("{'not': {'flag': 'a'}}"), p));
    }

    @Test
    void carriedCountersPointsKnows() {
        Player p = new Player();
        p.carried.put("minecraft:diamond", 2);
        p.state.counters.put("captured", 4L);
        p.state.points.put("research", 10L);
        p.state.known.add("smith");
        assertTrue(Cond.holds(cond("{'has': {'item': 'minecraft:diamond', 'count': 2}}"), p));
        assertFalse(Cond.holds(cond("{'has': {'item': 'minecraft:diamond', 'count': 3}}"), p));
        assertFalse(Cond.holds(cond("{'counter': {'name': 'captured', 'min': 5}}"), p));
        assertTrue(Cond.holds(cond("{'points': {'name': 'research', 'min': 10}}"), p));
        assertTrue(Cond.holds(cond("{'knows': 'smith'}"), p));
        assertFalse(Cond.holds(cond("{'knows': 'cook'}"), p));
    }

    @Test
    void anUnknownKeyNeverHolds() {
        assertFalse(Cond.holds(cond("{'moon': 'full'}"), new Player()));
    }

    @Test
    void aQuestThroughItsStates() {
        Player p = new Player();
        QuestDef first = quest(p, "first", "{'tasks': [{'id': 'dust', 'type': 'give', 'item': 'minecraft:glowstone_dust', 'count': 8}]}");
        QuestDef second = quest(p, "second", "{'requires': {'done': 'sorceress/first'}, 'tasks': []}");
        assertTrue(Cond.holds(cond("{'available': 'sorceress/first'}"), p));
        assertFalse(Cond.holds(cond("{'available': 'sorceress/second'}"), p));

        p.state.quests.put(first.id(), first.begin(p, 100));
        assertTrue(Cond.holds(cond("{'active': 'sorceress/first'}"), p));
        assertFalse(Cond.holds(cond("{'available': 'sorceress/first'}"), p));
        assertFalse(Cond.holds(cond("{'ready': 'sorceress/first'}"), p));

        assertEquals(5, QuestDef.add(first.task("dust"), p.state.quests.get(first.id()), 5));
        assertFalse(Cond.holds(cond("{'ready': 'sorceress/first'}"), p));
        // more is brought than is still wanted: only what is wanted is taken
        assertEquals(3, QuestDef.add(first.task("dust"), p.state.quests.get(first.id()), 64));
        assertTrue(Cond.holds(cond("{'ready': 'sorceress/first'}"), p));

        p.state.quests.get(first.id()).state = PlayerState.DONE;
        assertTrue(Cond.holds(cond("{'done': 'sorceress/first'}"), p));
        assertFalse(Cond.holds(cond("{'ready': 'sorceress/first'}"), p));
        assertTrue(Cond.holds(cond("{'available': 'sorceress/second'}"), p));
        assertNotNull(second);
    }

    // ---- tasks ----

    @Test
    void liveTasksAreLookedUpNotCounted() {
        Player p = new Player();
        QuestDef q = quest(p, "look", "{'tasks': [{'id': 'gem', 'type': 'have', 'item': '#c:gems', 'count': 3},"
                + "{'id': 'world', 'type': 'explore', 'dimension': 'minecraft:the_nether', 'count': 4}]}");
        PlayerState.Quest run = q.begin(p, 0);
        assertEquals(0, QuestDef.progress(q.task("gem"), run, p));
        p.carried.put("#c:gems", 5);
        assertEquals(3, QuestDef.progress(q.task("gem"), run, p), "never more than wanted");
        Seen nether = new Seen();
        for (int x = 0; x < 3; x++) nether.mark(x, 0);
        p.state.seen.put("minecraft:the_nether", nether);
        assertEquals(3, QuestDef.progress(q.task("world"), run, p));
        assertFalse(q.ready(run, p));
        nether.mark(40, -3);
        assertTrue(q.ready(run, p));
        // a carried item put down again: the task is open again
        p.carried.put("#c:gems", 1);
        assertFalse(q.ready(run, p));
    }

    @Test
    void aFreshCounterCountsFromTheQuestsStart() {
        Player p = new Player();
        p.state.counters.put("captured", 7L);
        QuestDef q = quest(p, "catch", "{'tasks': [{'id': 'all', 'type': 'counter', 'name': 'captured', 'count': 9},"
                + "{'id': 'new', 'type': 'counter', 'name': 'captured', 'count': 2, 'fresh': true}]}");
        PlayerState.Quest run = q.begin(p, 0);
        assertEquals(7, QuestDef.progress(q.task("all"), run, p));
        assertEquals(0, QuestDef.progress(q.task("new"), run, p));
        p.state.counters.put("captured", 9L);
        assertTrue(QuestDef.done(q.task("all"), run, p));
        assertTrue(QuestDef.done(q.task("new"), run, p));
    }

    @Test
    void aTaskWithoutANameIsNamedByItsPlace() {
        QuestDef q = QuestDef.parse("smith", "ore", json("{'tasks': [{'type': 'kill', 'entity': 'minecraft:zombie', 'count': 2}, {'type': 'talk', 'npc': 'cook'}]}"), 3);
        assertEquals("t0", q.tasks().get(0).id());
        assertEquals("t1", q.tasks().get(1).id());
        assertEquals(1, q.tasks().get(1).count());
        assertEquals(3, q.order());
        assertFalse(q.auto());
    }

    @Test
    void aQuestThatDoesNotFitIsRefusedWithAReason() {
        assertThrows(IllegalArgumentException.class, () -> QuestDef.parse("smith", "x", json("{'tasks': [{'type': 'dance'}]}"), 0));
        assertThrows(IllegalArgumentException.class, () -> QuestDef.parse("smith", "x", json("{'tasks': [{'type': 'give', 'count': 2}]}"), 0));
        assertThrows(IllegalArgumentException.class, () -> QuestDef.parse("smith", "x", json("{'tasks': [{'type': 'visit'}]}"), 0));
        assertThrows(IllegalArgumentException.class, () -> QuestDef.parse("smith", "x", json("{'tasks': [{'id': 'a', 'type': 'talk', 'npc': 'a'}, {'id': 'a', 'type': 'talk', 'npc': 'b'}]}"), 0));
        assertThrows(IllegalArgumentException.class, () -> QuestDef.parse("smith", "x", json("{'rewards': [{'cake': 1}]}"), 0));
        assertThrows(IllegalArgumentException.class, () -> QuestDef.parse("smith", "x", json("{'finish': 'never'}"), 0));
    }

    // ---- locks ----

    private static final Set<String> NONE = Set.of();

    @Test
    void aLockCatchesItemsByIdModAndTag() {
        LockRule r = LockRule.parse(json("{'id': 'star', 'unlock': 'starlight', 'items': ['@eternal_starlight', 'minecraft:elytra', '#c:rods/blaze'], 'dimensions': ['eternal_starlight:starlight']}"), 0);
        assertTrue(r.catchesItem("eternal_starlight:lunar_log", tag -> false));
        assertTrue(r.catchesItem("minecraft:elytra", tag -> false));
        assertFalse(r.catchesItem("minecraft:stick", tag -> false));
        assertTrue(r.catchesItem("minecraft:blaze_rod", tag -> tag.equals("c:rods/blaze")));
        assertFalse(r.catchesItem("eternal_starlight_extras:thing", tag -> false), "a mod is its whole name, not its beginning");
        assertTrue(r.catchesDimension("eternal_starlight:starlight"));
        assertFalse(r.catchesDimension("minecraft:the_end"));
        assertFalse(r.lifted(NONE));
        assertTrue(r.lifted(Set.of("starlight")));
        assertFalse(r.hide());
    }

    @Test
    void aLocksExceptionsStayOpen() {
        LockRule r = LockRule.parse(json("{'unlock': 'starlight', 'items': ['@eternal_starlight'], 'except': ['eternal_starlight:book', '#c:books']}"), 0);
        assertTrue(r.catchesItem("eternal_starlight:lunar_log", tag -> false));
        assertFalse(r.catchesItem("eternal_starlight:book", tag -> false));
        assertFalse(r.catchesItem("eternal_starlight:atlas", tag -> tag.equals("c:books")));
    }

    @Test
    void anEnchantmentLockLooksAtTheLevel() {
        LockRule two = LockRule.parse(json("{'unlock': 'enchant_2', 'enchant': {'above': 1}}"), 0);
        assertFalse(two.catchesEnchant("minecraft:efficiency", 1, tag -> false));
        assertTrue(two.catchesEnchant("minecraft:efficiency", 2, tag -> false));
        assertTrue(two.catchesEnchant("minecraft:mending", 5, tag -> false));
        assertFalse(two.hasItems());
        LockRule only = LockRule.parse(json("{'unlock': 'mending', 'enchant': {'above': 0, 'of': ['minecraft:mending', '#c:curses']}}"), 1);
        assertTrue(only.catchesEnchant("minecraft:mending", 1, tag -> false));
        assertFalse(only.catchesEnchant("minecraft:efficiency", 5, tag -> false));
        assertTrue(only.catchesEnchant("minecraft:vanishing_curse", 1, tag -> tag.equals("c:curses")));
    }

    @Test
    void levelsOfEnchantmentsAreSeveralLocks() {
        LockRule two = LockRule.parse(json("{'unlock': 'enchant_2', 'enchant': {'above': 1}}"), 0);
        LockRule three = LockRule.parse(json("{'unlock': 'enchant_3', 'enchant': {'above': 2}}"), 1);
        Set<String> has = new HashSet<>(Set.of("enchant_2"));
        // sharpness III: the first lock is lifted, the second still holds
        assertTrue(two.catchesEnchant("minecraft:sharpness", 3, t -> false) && two.lifted(has));
        assertTrue(three.catchesEnchant("minecraft:sharpness", 3, t -> false) && !three.lifted(has));
        // sharpness II is free now
        assertFalse(three.catchesEnchant("minecraft:sharpness", 2, t -> false));
    }

    @Test
    void aComponentLockLooksAtTheValueAsItsCodecWritesIt() {
        LockRule epic = LockRule.parse(json("{'unlock': 'smith_epic', 'component': {'id': 'apotheosis:rarity', 'values': ['apotheosis:epic', 'apotheosis:mythic']}}"), 0);
        assertTrue(epic.hasComponent());
        assertFalse(epic.hasItems());
        assertTrue(epic.component().catches(json("{'v': 'apotheosis:epic'}").get("v")));
        assertFalse(epic.component().catches(json("{'v': 'apotheosis:rare'}").get("v")));
        assertFalse(epic.component().catches(null));
        assertFalse(epic.component().catches(json("{'v': {'id': 'apotheosis:epic'}}").get("v")), "only a value that is written as one word");
    }

    @Test
    void aComponentLockLooksIntoWhatAnItemCarries() {
        // Apotheosis' socketed gems are written like a container: slots with item stacks and their components
        LockRule perfect = LockRule.parse(json("{'unlock': 'smith_perfect', 'component': {'id': 'apotheosis:purity', 'values': ['perfect'], 'inside': ['apotheosis:socketed_gems']}}"), 0);
        JsonElement sockets = json("{'v': [{'slot': 0, 'item': {'id': 'apotheosis:gem', 'count': 1, 'components': {'apotheosis:gem': 'apotheosis:core/ballast', 'apotheosis:purity': 'flawed'}}},"
                + "{'slot': 1, 'item': {'id': 'apotheosis:gem', 'count': 1, 'components': {'apotheosis:gem': 'apotheosis:core/brawlers', 'apotheosis:purity': 'perfect'}}}]}").get("v");
        assertTrue(perfect.component().catchesInside(sockets));
        JsonElement flawed = json("{'v': [{'slot': 0, 'item': {'id': 'apotheosis:gem', 'components': {'apotheosis:purity': 'flawed'}}}]}").get("v");
        assertFalse(perfect.component().catchesInside(flawed));
        // the word alone is not enough: it has to be the component's
        JsonElement named = json("{'v': [{'slot': 0, 'item': {'id': 'minecraft:stick', 'components': {'minecraft:custom_name': 'perfect'}}}]}").get("v");
        assertFalse(perfect.component().catchesInside(named));
        assertEquals(java.util.List.of("apotheosis:socketed_gems"), perfect.component().inside());
    }

    @Test
    void aFeatureCatchesNothingAndNamesItsUnlock() {
        LockRule pup = LockRule.parse(json("{'id': 'huntress_ghost_pup', 'unlock': 'cosmetic.ghost_pup', 'from': 'huntress', 'name': {'de': 'Geisterwelpe', 'en': 'Ghost pup'},"
                + "'text': {'de': 'Ein Welpe.', 'en': 'A pup.'}, 'feature': true}"), 0);
        assertTrue(pup.feature());
        assertFalse(pup.hasItems() || pup.hasEnchant() || pup.hasComponent());
        assertFalse(pup.lifted(NONE));
        assertTrue(pup.lifted(Set.of("cosmetic.ghost_pup")));
        assertThrows(IllegalArgumentException.class, () -> LockRule.parse(json("{'unlock': 'x', 'feature': true, 'component': {'id': 'a:b', 'values': ['c']}}"), 0));
    }

    @Test
    void aLockThatDoesNotFitIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> LockRule.parse(json("{'items': ['minecraft:stick']}"), 0));
        assertThrows(IllegalArgumentException.class, () -> LockRule.parse(json("{'unlock': 'x'}"), 0));
        assertThrows(IllegalArgumentException.class, () -> LockRule.parse(json("{'unlock': 'x', 'items': ['stick']}"), 0));
        assertThrows(IllegalArgumentException.class, () -> LockRule.parse(json("{'unlock': 'x', 'items': ['minecraft:stick'], 'show': 'loud'}"), 0));
        assertThrows(IllegalArgumentException.class, () -> LockRule.parse(json("{'unlock': 'x', 'component': {'values': ['a']}}"), 0));
        assertThrows(IllegalArgumentException.class, () -> LockRule.parse(json("{'unlock': 'x', 'component': {'id': 'a:b'}}"), 0));
    }

    @Test
    void aLockComesBackFromWhatAGameIsSent() {
        LockRule r = LockRule.parse(json("{'id': 'e', 'unlock': 'u', 'from': 'sorceress', 'name': {'de': 'N'}, 'text': 'T', 'items': ['#a:b'], 'except': ['a:c'], 'enchant': {'above': 2, 'of': ['a:b']}, 'show': 'hide'}"), 0);
        LockRule back = LockRule.parse(r.toJson(), 9);
        assertEquals(r, back);
        LockRule c = LockRule.parse(json("{'id': 'c', 'unlock': 'v', 'component': {'id': 'a:rarity', 'values': ['a:epic'], 'inside': ['a:gems']}}"), 0);
        assertEquals(c, LockRule.parse(c.toJson(), 3));
        LockRule f = LockRule.parse(json("{'id': 'f', 'unlock': 'cosmetic.wings', 'name': 'W', 'text': 'T', 'feature': true}"), 0);
        assertEquals(f, LockRule.parse(f.toJson(), 3));
    }

    // ---- who fought a boss ----

    @Test
    void aBossCountsForEveryoneWhoFoughtItLately() {
        Fighters f = new Fighters();
        java.util.UUID boss = java.util.UUID.randomUUID(), other = java.util.UUID.randomUUID();
        java.util.UUID ann = java.util.UUID.randomUUID(), ben = java.util.UUID.randomUUID(), cid = java.util.UUID.randomUUID();
        f.hurt(boss, ann, 100);
        f.hurt(boss, ben, 100);
        f.hurt(boss, ann, 2000);                 // ann fights on
        f.hurt(other, cid, 2000);
        java.util.List<java.util.UUID> won = f.died(boss, 2100);
        assertTrue(won.contains(ann), "still fighting");
        assertFalse(won.contains(ben), "hit it once, more than a minute ago");
        assertTrue(f.died(boss, 2100).isEmpty(), "a boss dies once");
        assertEquals(1, f.size());
        f.forgetOld(2000 + Fighters.MEMORY + 1);
        assertEquals(0, f.size(), "a boss nobody fought for a minute is forgotten");
    }

    // ---- a player's state ----

    @Test
    void aStateComesBackFromItsFileAsItWentIn() {
        PlayerState s = new PlayerState();
        s.season = 2;
        s.known.add("sorceress");
        PlayerState.Quest q = new PlayerState.Quest();
        q.tasks.put("dust", 5L);
        q.started = 123;
        s.quests.put("sorceress/first", q);
        PlayerState.Quest d = new PlayerState.Quest();
        d.state = PlayerState.DONE;
        d.finished = 456;
        s.quests.put("sorceress/zero", d);
        s.unlocks.add("starlight");
        s.flags.add("met");
        s.counters.put("captured", 4L);
        s.points.put("research", 15L);
        s.effects.put("minecraft:haste", 2);
        s.attributes.put("minecraft:generic.max_health", 2.0);
        Seen seen = new Seen();
        seen.mark(0, 0);
        seen.mark(-1, -1);
        seen.mark(1000, -2000);
        assertFalse(seen.mark(0, 0), "a chunk is seen once");
        s.seen.put("minecraft:overworld", seen);
        s.followed = "sorceress/first";

        PlayerState back = PlayerState.fromJson(JsonParser.parseString(s.toJson().toString()).getAsJsonObject());
        assertEquals(s.toJson(), back.toJson());
        assertEquals(2, back.season);
        assertTrue(back.active("sorceress/first") && back.done("sorceress/zero"));
        assertEquals(5L, back.quests.get("sorceress/first").tasks.get("dust"));
        assertEquals(3, back.seen("minecraft:overworld"));
        assertTrue(back.seen.get("minecraft:overworld").has(-1, -1) && back.seen.get("minecraft:overworld").has(1000, -2000));
        assertFalse(back.seen.get("minecraft:overworld").has(1, 1));
        assertFalse(back.empty());
    }

    @Test
    void aStateWithoutASeasonBelongsToNoneYet() {
        assertEquals(-1, new PlayerState().season);
        assertEquals(-1, PlayerState.fromJson(json("{'known': ['a']}")).season);
        assertTrue(PlayerState.fromJson(null).empty());
    }

    // ---- texts and conversations ----

    @Test
    void aTextIsPickedByLanguage() {
        JsonElement both = json("{'t': {'de': 'Hallo', 'en': 'Hello'}}").get("t");
        assertEquals("de", Texts.lang("de_at"));
        assertEquals("en", Texts.lang("fr_fr"));
        assertEquals("Hallo", Texts.pick(both, "de"));
        assertEquals("Hello", Texts.pick(both, "en"));
        assertEquals("Hallo", Texts.pick(json("{'t': {'de': 'Hallo'}}").get("t"), "en"), "the other language rather than nothing");
        assertEquals("Moin", Texts.pick(json("{'t': 'Moin'}").get("t"), "en"));
        assertEquals("", Texts.pick(null, "de"));
    }

    @Test
    void aConversationMustLeadSomewhere() {
        TalkDef t = TalkDef.parse("sorceress", json("{'nodes': {'hello': {'line': 'greeting', 'choices': [{'text': 'Bye'}, {'text': 'More', 'go': 'more', 'do': [{'flag': 'asked'}]}]},"
                + "'more': {'text': 'So.', 'next': 'hello'}}}"));
        assertEquals("hello", t.start().get(0).go(), "without a start the first node opens");
        assertEquals(2, t.nodes().get("hello").choices().size());
        assertEquals("", t.nodes().get("hello").choices().get(0).go());
        assertThrows(IllegalArgumentException.class, () -> TalkDef.parse("x", json("{'nodes': {'a': {'text': 'A', 'next': 'b'}}}")));
        assertThrows(IllegalArgumentException.class, () -> TalkDef.parse("x", json("{'nodes': {'a': {'text': 'A', 'choices': [{'text': 'B', 'go': 'nowhere'}]}}}")));
        assertThrows(IllegalArgumentException.class, () -> TalkDef.parse("x", json("{'nodes': {'a': {}}}")));
        assertThrows(IllegalArgumentException.class, () -> TalkDef.parse("x", json("{'nodes': {'a': {'text': 'A', 'do': [{'explode': 1}]}}}")));
        assertThrows(IllegalArgumentException.class, () -> TalkDef.parse("x", json("{'start': [{'go': 'b'}], 'nodes': {'a': {'text': 'A'}}}")));
    }
}
