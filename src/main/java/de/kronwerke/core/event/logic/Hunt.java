package de.kronwerke.core.event.logic;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import de.kronwerke.core.event.logic.EventData.Pos;
import de.kronwerke.core.event.logic.EventData.Riddle;
import de.kronwerke.core.event.logic.EventData.Rules;
import de.kronwerke.core.event.logic.EventData.Spot;
import de.kronwerke.core.event.logic.EventData.Station;

/**
 * The scavenger hunt as a machine without a game (docs/EVENT.md). Everybody follows a trail of
 * their own; at every station two players meet (three when one would be left over) and solve
 * a riddle each holds a piece of. Nobody waits on a schedule: whoever becomes free is paired
 * at once with somebody free they have not met, the one free longest first, and both are sent
 * to a free station about as far for one as for the other, the stations taken in turn so the
 * players stay spread over the world. Who finds nobody free gets a little task nearby and is
 * paired the moment somebody is free. A partner who does not come is let go and the one
 * waiting gets somebody else. The finale sends everybody to the treasure, which opens when
 * all have brought their piece.
 *
 * Time is the evening's own clock in milliseconds, which stands while the evening is paused;
 * the server passes it in, the tests make it up. What happens is told as notes, which the
 * server turns into lines, sounds and what each game shows.
 */
public final class Hunt {
    public enum Phase { ARRIVE, SPREAD, FINALE, DONE }

    /** What a player is doing, as the screen and the status name it. */
    public enum State { FREE, SOLO, TRAVEL, WAIT, TOGETHER, FINALE, DELIVERED, OFFLINE }

    public enum Kind {
        /** a new clue: go to a station, a partner is on the way there */
        PAIRED,
        /** the player joins a pair on its way, making three */
        TRIO,
        /** a third player joins the pair */
        TRIO_JOINED,
        /** at the station, the partner is not there yet */
        ARRIVED,
        /** everybody is there: the pieces are shown */
        TOGETHER,
        HINT_READY,
        HINT,
        /** an answer that is not it; text is the answer and who gave it */
        WRONG,
        SOLVED,
        /** the time ran out: the solution is shown and the station counts as solved with help */
        SOLUTION,
        /** the partner did not come or left; the player waiting gets another */
        PARTNER_LOST,
        /** a new partner comes to the station where the player waits */
        PARTNER_NEW,
        /** the player came too late and gets a new clue */
        TOO_LATE,
        /** nobody free: a little task nearby */
        SOLO,
        SOLO_DONE,
        SOLO_OVER,
        /** nobody free and no little task near: the player is told a partner is being looked for */
        LOOKING,
        FINALE,
        DELIVERED,
        OPEN
    }

    public record Note(Kind kind, String player, String text) {
    }

    /** A player of the evening; kept when they leave, so who they met counts when they come back. */
    public static final class Runner {
        public final String id;
        public String name;
        boolean online = true, active = true;
        Pos pos;
        long freeSince, poolSince, waitSince, emptyAcc, lastActive;
        Meeting meeting;
        Spot solo;
        long soloSince;
        boolean looked, pooled;
        final Set<String> soloDone = new HashSet<>();
        final Map<String, Integer> met = new LinkedHashMap<>();
        final Set<String> visited = new LinkedHashSet<>();
        /** "station#riddle" for every riddle the player was given: one seen is not given again. */
        final Set<String> riddles = new HashSet<>();
        int solved, helped, firstRole, solos, trios;
        boolean finale, delivered;
        int piece = -1;
        /** How long each time in the pool lasted, and how long of it had nothing to do (before a little task or a partner). */
        final List<Long> pools = new ArrayList<>(), empties = new ArrayList<>();

        Runner(String id, String name) {
            this.id = id;
            this.name = name;
        }

        public boolean online() {
            return online;
        }

        public Pos pos() {
            return pos;
        }

        public Meeting meeting() {
            return meeting;
        }

        public Spot solo() {
            return solo;
        }

        /** The people met, in order, by id. */
        public Set<String> met() {
            return met.keySet();
        }

        public int contacts() {
            return met.size();
        }

        public int timesMet(String other) {
            return met.getOrDefault(other, 0);
        }

        public Set<String> visited() {
            return visited;
        }

        public int solved() {
            return solved;
        }

        public int helped() {
            return helped;
        }

        public int solos() {
            return solos;
        }

        public int trios() {
            return trios;
        }

        public boolean finale() {
            return finale;
        }

        public boolean delivered() {
            return delivered;
        }

        public int piece() {
            return piece;
        }

        public List<Long> pools() {
            return pools;
        }

        public List<Long> empties() {
            return empties;
        }

        boolean inPool() {
            return online && meeting == null && !finale;
        }
    }

    /** Two or three players at a station. */
    public static final class Meeting {
        public final int number;
        Place place;
        final List<Runner> members = new ArrayList<>();
        final long created;
        final Map<String, Long> joined = new HashMap<>(), due = new HashMap<>(), arrived = new HashMap<>();
        final Map<String, Integer> roles = new HashMap<>(), clues = new HashMap<>();
        /** Who was let go from it: not sent back to it. */
        final Set<String> dropped = new HashSet<>();
        final int riddle;
        long together = -1, openSince = -1;
        boolean hintReady, hintTaken;

        Meeting(int number, Place place, long created, int riddle) {
            this.number = number;
            this.place = place;
            this.created = created;
            this.riddle = riddle;
        }

        public Place place() {
            return place;
        }

        public List<Runner> members() {
            return members;
        }

        public boolean together() {
            return together >= 0;
        }

        public long togetherSince() {
            return together;
        }

        public boolean arrived(String id) {
            return arrived.containsKey(id);
        }

        /** When the player was sent here. */
        public long joinedAt(String id) {
            return joined.getOrDefault(id, created);
        }

        public Riddle riddle() {
            return place.def.riddles().get(riddle);
        }

        public int riddleIndex() {
            return riddle;
        }

        /** Which piece of the riddle the player holds. */
        public int role(String id) {
            return roles.getOrDefault(id, 0);
        }

        /** Which of the station's clues led the player there. */
        public int clue(String id) {
            return clues.getOrDefault(id, 0);
        }

        public boolean hintReady() {
            return hintReady;
        }

        public boolean hintTaken() {
            return hintTaken;
        }

        public boolean open() {
            return openSince >= 0;
        }
    }

    /** A station as the evening uses it. */
    public static final class Place {
        public final Station def;
        Meeting meeting;
        long lastUsed = Long.MIN_VALUE;
        int uses;
        final int offset;

        Place(Station def, int offset) {
            this.def = def;
            this.offset = offset;
        }

        public Meeting meeting() {
            return meeting;
        }

        public int uses() {
            return uses;
        }
    }

    private EventData data;
    private Rules rules;
    private final Map<String, Runner> runners = new LinkedHashMap<>();
    private final List<Place> places = new ArrayList<>();
    private final Set<String> never = new HashSet<>();
    private final List<Note> notes = new ArrayList<>();
    private final Random random;
    private Phase phase = Phase.ARRIVE;
    private int meetings, pieces, made;
    /** Puts a made-up spot onto the ground; the server sets it, the tests leave it. */
    public java.util.function.UnaryOperator<Pos> ground = p -> p;
    private long finaleSince = -1;

    public Hunt(EventData data, long seed) {
        this.random = new Random(seed);
        setData(data);
    }

    /** New data (a reload): stations keep what they know by name; a meeting at a station that is gone is let go. */
    public void setData(EventData data) {
        this.data = data;
        this.rules = data.rules();
        Map<String, Place> old = new HashMap<>();
        for (Place p : places) old.put(p.def.id(), p);
        places.clear();
        for (Station s : data.stations()) {
            Place before = old.remove(s.id());
            Place p = new Place(s, before != null ? before.offset : random.nextInt(97));
            if (before != null) {
                p.lastUsed = before.lastUsed;
                p.uses = before.uses;
            }
            places.add(p);
        }
        for (Runner r : runners.values()) {
            Meeting m = r.meeting;
            if (m == null) continue;
            Place now = place(m.place.def.id());
            if (now == null || m.riddle >= now.def.riddles().size()) {
                // the station or its riddle went away under the meeting: everybody gets a new clue
                for (Runner x : List.copyOf(m.members)) {
                    x.meeting = null;
                    free(x, 0);
                }
            } else {
                m.place = now;
                now.meeting = m;
            }
        }
    }

    // ---- what the server asks ----

    public EventData data() {
        return data;
    }

    public Rules rules() {
        return rules;
    }

    public Phase phase() {
        return phase;
    }

    public Collection<Runner> runners() {
        return runners.values();
    }

    public Runner runner(String id) {
        return runners.get(id);
    }

    public Runner byName(String name) {
        for (Runner r : runners.values()) if (r.name.equalsIgnoreCase(name)) return r;
        return null;
    }

    public List<Place> places() {
        return places;
    }

    public Place place(String id) {
        for (Place p : places) if (p.def.id().equals(id)) return p;
        return null;
    }

    public int meetingsSoFar() {
        return meetings;
    }

    /** The notes since the last call. */
    public List<Note> drain() {
        List<Note> out = new ArrayList<>(notes);
        notes.clear();
        return out;
    }

    public State state(Runner r) {
        if (!r.online) return State.OFFLINE;
        if (r.delivered) return State.DELIVERED;
        if (r.finale) return State.FINALE;
        if (r.meeting != null) {
            if (r.meeting.together()) return State.TOGETHER;
            return r.meeting.arrived(r.id) ? State.WAIT : State.TRAVEL;
        }
        return r.solo != null ? State.SOLO : State.FREE;
    }

    /** Where the player is headed: the station, the spot of the little task, the treasure; null when nowhere. */
    public Pos target(Runner r) {
        if (r.finale && !r.delivered) return data.treasure().pos();
        if (r.delivered) return null;
        if (r.meeting != null) return r.meeting.place.def.pos();
        if (r.solo != null) return r.solo.pos();
        return null;
    }

    /** The others of the player's meeting. */
    public List<Runner> partners(Runner r) {
        if (r.meeting == null) return List.of();
        List<Runner> out = new ArrayList<>(r.meeting.members);
        out.remove(r);
        return out;
    }

    public double radius(Place p) {
        return p.def.radius() > 0 ? p.def.radius() : rules.stationRadius();
    }

    /** "a|b" with the names in small letters, sorted: one entry for both directions. */
    private static String pairKey(String a, String b) {
        String x = a.toLowerCase(Locale.ROOT), y = b.toLowerCase(Locale.ROOT);
        return x.compareTo(y) <= 0 ? x + "|" + y : y + "|" + x;
    }

    /** These two are never sent to each other; returns false when they already were not. */
    public boolean never(String a, String b, boolean on) {
        return on ? never.add(pairKey(a, b)) : never.remove(pairKey(a, b));
    }

    public Set<String> neverPairs() {
        return never;
    }

    // ---- who comes and goes ----

    /** A player comes (the first time, or back): into the pool, or straight to the treasure in the finale. */
    public Runner join(String id, String name, Pos pos, long now) {
        Runner r = runners.get(id);
        boolean back = r != null;
        if (r == null) {
            r = new Runner(id, name);
            runners.put(id, r);
        }
        r.name = name;
        if (back && r.online) {
            r.pos = pos;
            return r;
        }
        r.online = true;
        r.active = true;
        r.pos = pos;
        r.lastActive = now;
        if (phase == Phase.FINALE && !r.delivered) toFinale(r, now);
        else if (!r.finale) free(r, now);
        return r;
    }

    /** A player leaves: out of the pool and out of their meeting, whose others go on or get somebody else. */
    public void leave(String id, long now) {
        Runner r = runners.get(id);
        if (r == null || !r.online) return;
        closePool(r, now);
        r.online = false;
        r.solo = null;
        Meeting m = r.meeting;
        if (m != null) drop(m, List.of(r), now);
    }

    /** Where the player is and whether they moved lately (not away from the keyboard). */
    public void move(String id, Pos pos, boolean active, long now) {
        Runner r = runners.get(id);
        if (r == null) return;
        r.pos = pos;
        r.active = active;
        if (active) r.lastActive = now;
    }

    // ---- the evening ----

    public void start(long now) {
        if (phase != Phase.ARRIVE) return;
        phase = Phase.SPREAD;
        // whoever came first is first in line
        long at = now - runners.size();
        for (Runner r : runners.values()) {
            at++;
            if (r.online) free(r, at);
        }
    }

    /** Everybody heads for the treasure: no new meetings; pairs that are together finish, the others go straight away. */
    public void finale(long now) {
        if (phase == Phase.FINALE || phase == Phase.DONE) return;
        phase = Phase.FINALE;
        finaleSince = now;
        for (Place p : places) {
            Meeting m = p.meeting;
            if (m == null || m.together()) continue;
            p.meeting = null;
            for (Runner x : List.copyOf(m.members)) x.meeting = null;
        }
        for (Runner r : runners.values()) {
            if (r.online && r.meeting == null) toFinale(r, now);
        }
    }

    public long finaleSince() {
        return finaleSince;
    }

    /** The treasure opens: by itself when everybody has brought their piece, or because an admin says so. */
    public void open(long now) {
        if (phase == Phase.DONE) return;
        phase = Phase.DONE;
        for (Runner r : runners.values()) if (r.online) note(Kind.OPEN, r, "");
    }

    /** Back to before the start, with nobody met and every station unused; the players stay. */
    public void reset(long now) {
        phase = Phase.ARRIVE;
        finaleSince = -1;
        meetings = 0;
        pieces = 0;
        for (Place p : places) {
            p.meeting = null;
            p.uses = 0;
            p.lastUsed = Long.MIN_VALUE;
        }
        runners.values().removeIf(r -> !r.online);
        for (Runner r : runners.values()) {
            r.meeting = null;
            r.solo = null;
            r.met.clear();
            r.visited.clear();
            r.riddles.clear();
            r.soloDone.clear();
            r.solved = r.helped = r.firstRole = r.solos = r.trios = 0;
            r.finale = r.delivered = false;
            r.piece = -1;
            r.pools.clear();
            r.empties.clear();
            free(r, now);
        }
        notes.clear();
    }

    // ---- what players do ----

    public enum Answer { RIGHT, WRONG, NOT_TOGETHER, NO_STATION }

    public Answer answer(String id, String text, long now) {
        Runner r = runners.get(id);
        if (r == null || r.meeting == null) return Answer.NO_STATION;
        Meeting m = r.meeting;
        if (!m.together()) return Answer.NOT_TOGETHER;
        if (m.riddle().accepts(text)) {
            solve(m, now, false);
            return Answer.RIGHT;
        }
        for (Runner x : m.members) notes.add(new Note(Kind.WRONG, x.id, r.name + ": " + text));
        return Answer.WRONG;
    }

    /** The hint, once the time for it has come; shown to everybody at the station. */
    public boolean hint(String id) {
        Runner r = runners.get(id);
        if (r == null || r.meeting == null || !r.meeting.hintReady) return false;
        Meeting m = r.meeting;
        if (!m.hintTaken) {
            m.hintTaken = true;
            for (Runner x : m.members) note(Kind.HINT, x, r.name);
        }
        return true;
    }

    /**
     * An admin pairs two players by hand: whatever they were doing is let go, and they are sent
     * to a station even if they met before. Returns null when it worked, else why not.
     */
    public String force(String a, String b, long now) {
        Runner x = byName(a), y = byName(b);
        if (x == null || y == null) return "unknown player";
        if (x == y) return "the same player twice";
        if (!x.online || !y.online) return "not online";
        if (phase != Phase.SPREAD) return "the hunt is not running";
        for (Runner r : List.of(x, y)) {
            if (r.meeting != null) drop(r.meeting, List.of(r), now);
            r.meeting = null;
            free(r, now);
        }
        Place p = choosePlace(List.of(x, y), now, true);
        if (p == null) return "no station is free";
        form(p, List.of(x, y), now);
        return null;
    }

    /** One round of pairing now, as if everybody in the pool had waited long enough for a repeat or a station twice. */
    public int forceRound(long now) {
        int before = meetings;
        pair(now, true);
        return meetings - before;
    }

    // ---- the clock ----

    public void tick(long now) {
        if (phase == Phase.ARRIVE || phase == Phase.DONE) return;
        for (Place p : places) {
            Meeting m = p.meeting;
            if (m != null) meeting(m, now);
        }
        if (phase == Phase.SPREAD) {
            pair(now, false);
            if (rules.finaleAt() > 0 && now >= rules.finaleAt() * 60_000L) finale(now);
        }
        for (Runner r : runners.values()) {
            if (!r.online) continue;
            if (r.solo != null) soloTick(r, now);
            if (phase == Phase.FINALE && r.meeting == null && !r.finale) toFinale(r, now);
            if (r.finale && !r.delivered && data.treasure().pos() != null && r.pos != null && r.pos.within(data.treasure().pos(), data.treasure().radius())) {
                r.delivered = true;
                note(Kind.DELIVERED, r, "");
            }
        }
        if (phase == Phase.FINALE && everybodyDelivered()) open(now);
    }

    /** Whether everybody who is on and at the keyboard has brought their piece; nobody there is not everybody. */
    public boolean everybodyDelivered() {
        int there = 0;
        for (Runner r : runners.values()) {
            if (!r.online || !r.active) continue;
            if (!r.delivered) return false;
            there++;
        }
        return there > 0;
    }

    /** Who is still missing at the treasure. */
    public List<Runner> missing() {
        List<Runner> out = new ArrayList<>();
        for (Runner r : runners.values()) if (r.online && !r.delivered) out.add(r);
        return out;
    }

    private void meeting(Meeting m, long now) {
        Place p = m.place;
        double radius = radius(p);
        for (Runner r : m.members) {
            if (m.arrived.containsKey(r.id) || r.pos == null || !r.pos.within(p.def.pos(), radius)) continue;
            m.arrived.put(r.id, now);
            if (!m.together() && m.arrived.size() < m.members.size()) note(Kind.ARRIVED, r, "");
        }
        if (!m.together()) {
            if (m.members.size() >= 2 && m.arrived.size() == m.members.size()) {
                m.together = now;
                m.openSince = -1;
                for (Runner a : m.members) {
                    for (Runner b : m.members) if (a != b) a.met.merge(b.id, 1, Integer::sum);
                }
                for (Runner r : m.members) note(Kind.TOGETHER, r, "");
                return;
            }
            if (m.open()) {
                // the one left waits at the station a little while for a new partner, then goes back to the pool first in line
                Runner left = m.members.get(0);
                Long there = m.arrived.get(left.id);
                boolean waited = there != null && now - Math.max(m.openSince, there) >= rules.openWait() * 1000L;
                boolean lost = there == null && now - m.created > rules.travelTimeout() * 1000L;
                if (waited || lost || !left.online) {
                    release(m);
                    if (left.online) free(left, Math.min(m.openSince, there == null ? now : there));
                }
                return;
            }
            long first = Long.MAX_VALUE;
            for (long t : m.arrived.values()) first = Math.min(first, t);
            List<Runner> absent = new ArrayList<>();
            for (Runner r : m.members) {
                if (m.arrived.containsKey(r.id)) continue;
                boolean late = first != Long.MAX_VALUE && now > Math.max(first, m.due.get(r.id)) + rules.arriveTimeout() * 1000L;
                // away from the keyboard while the partner is there and waits
                boolean away = first != Long.MAX_VALUE && !r.active && now - r.lastActive > rules.arriveTimeout() * 1000L;
                if (late || away || !r.online) absent.add(r);
            }
            if (first == Long.MAX_VALUE && now - m.created > rules.travelTimeout() * 1000L) absent.addAll(m.members);
            if (!absent.isEmpty()) drop(m, absent, now);
            return;
        }
        if (!m.hintReady && now - m.together >= rules.hintAfter() * 1000L) {
            m.hintReady = true;
            for (Runner r : m.members) note(Kind.HINT_READY, r, "");
        }
        if (now - m.together >= rules.solutionAfter() * 1000L) solve(m, now, true);
    }

    /** Players leave a meeting before it began: they get a new clue, and whoever is left goes on, waits for another, or gets one too. */
    private void drop(Meeting m, List<Runner> gone, long now) {
        boolean began = m.together();
        for (Runner r : gone) {
            m.dropped.add(r.id);
            m.members.remove(r);
            m.arrived.remove(r.id);
            r.meeting = null;
            if (r.online) {
                free(r, now);
                note(Kind.TOO_LATE, r, "");
            }
        }
        if (began) {
            // the pieces were already out: with fewer than two the riddle cannot be solved, so it is let go and counts as met
            if (m.members.size() >= 2) return;
            for (Runner r : List.copyOf(m.members)) {
                note(Kind.PARTNER_LOST, r, "");
                r.meeting = null;
                free(r, now);
            }
            release(m);
            return;
        }
        if (m.members.size() >= 2) return;
        if (m.members.isEmpty()) {
            release(m);
            return;
        }
        Runner left = m.members.get(0);
        if (phase != Phase.SPREAD) {
            release(m);
            free(left, now);
            return;
        }
        m.openSince = now;
        note(Kind.PARTNER_LOST, left, "");
    }

    /** The station is free again; whoever is still in the meeting leaves it. */
    private void release(Meeting m) {
        if (m.place.meeting == m) m.place.meeting = null;
        for (Runner r : m.members) if (r.meeting == m) r.meeting = null;
        m.members.clear();
    }

    private void solve(Meeting m, long now, boolean helped) {
        Place p = m.place;
        p.meeting = null;
        for (Runner r : m.members) {
            r.visited.add(p.def.id());
            if (helped) r.helped++;
            else r.solved++;
            r.meeting = null;
            note(helped ? Kind.SOLUTION : Kind.SOLVED, r, p.def.id() + "#" + m.riddle);
            if (phase == Phase.FINALE) toFinale(r, now);
            else free(r, now);
        }
        m.members.clear();
    }

    private void toFinale(Runner r, long now) {
        closePool(r, now);
        r.solo = null;
        if (r.finale) return;
        r.finale = true;
        r.piece = pieces++;
        note(Kind.FINALE, r, "");
    }

    // ---- the pool ----

    /** Into the pool, free since then (earlier for somebody who already waited at a station). */
    private void free(Runner r, long since) {
        r.freeSince = since;
        r.poolSince = since;
        r.waitSince = since;
        r.emptyAcc = 0;
        r.solo = null;
        r.looked = false;
        r.pooled = phase != Phase.ARRIVE;
    }

    /** The pool time ends (paired, gone, the finale): it is counted, and how much of it had nothing to do. */
    private void closePool(Runner r, long now) {
        if (!r.pooled) return;
        r.pooled = false;
        r.pools.add(Math.max(0, now - r.poolSince));
        r.empties.add(r.emptyAcc + (r.solo == null ? Math.max(0, now - r.waitSince) : 0));
        r.poolSince = now;
        r.waitSince = now;
        r.emptyAcc = 0;
    }

    private boolean allowed(Runner a, Runner b, long now, boolean force) {
        if (never.contains(pairKey(a.name, b.name))) return false;
        if (a.timesMet(b.id) == 0) return true;
        long need = rules.repeatAfter() * 1000L;
        return force || (now - a.freeSince >= need && now - b.freeSince >= need);
    }

    private List<Runner> pool(long now) {
        List<Runner> pool = new ArrayList<>();
        for (Runner r : runners.values()) if (r.inPool() && r.active) pool.add(r);
        pool.sort(Comparator.<Runner>comparingLong(r -> r.freeSince).thenComparing(r -> r.id));
        return pool;
    }

    private void pair(long now, boolean force) {
        List<Runner> pool = pool(now);
        Set<Runner> taken = new HashSet<>();
        // somebody waits at a station for a new partner: the nearest one free who may goes there
        List<Meeting> open = new ArrayList<>();
        for (Place p : places) if (p.meeting != null && p.meeting.open() && p.meeting.members.size() == 1) open.add(p.meeting);
        open.sort(Comparator.comparingLong(m -> m.openSince));
        for (Meeting m : open) {
            Runner waiting = m.members.get(0);
            Runner best = null;
            double bestD = Double.MAX_VALUE;
            for (Runner q : pool) {
                if (taken.contains(q) || m.dropped.contains(q.id) || q.visited.contains(m.place.def.id()) || !allowed(waiting, q, now, force)) continue;
                double d = q.pos == null ? 1e6 : q.pos.distance(m.place.def.pos()) + 200 * waiting.timesMet(q.id);
                if (d < bestD) {
                    bestD = d;
                    best = q;
                }
            }
            if (best == null) continue;
            taken.add(best);
            closePool(best, now);
            enter(m, best, now);
            m.openSince = -1;
            note(Kind.PAIRED, best, "");
            note(Kind.PARTNER_NEW, waiting, best.name);
        }
        // pairs: the one free longest first, with the partner not met who is free longest
        for (Runner p : pool) {
            if (taken.contains(p)) continue;
            List<Runner> cands = new ArrayList<>();
            for (Runner q : pool) if (q != p && !taken.contains(q) && allowed(p, q, now, force)) cands.add(q);
            if (cands.isEmpty()) continue;
            cands.sort(Comparator.<Runner>comparingInt(q -> p.timesMet(q.id)).thenComparingLong(q -> q.freeSince).thenComparing(q -> q.id));
            for (Runner q : cands) {
                Place place = choosePlace(List.of(p, q), now, force);
                if (place == null) continue;
                taken.add(p);
                taken.add(q);
                form(place, List.of(p, q), now);
                break;
            }
        }
        // whoever is left: with a pair on its way, as a third; else a little task nearby
        for (Runner p : pool) {
            if (taken.contains(p) || p.meeting != null) continue;
            long waited = now - p.freeSince;
            boolean stationsFull = true;
            for (Place pl : places) if (pl.meeting == null && !p.visited.contains(pl.def.id())) stationsFull = false;
            if (force || waited >= rules.trioAfter() * 1000L || stationsFull) {
                Meeting m = trio(p, now, stationsFull);
                if (m != null) {
                    taken.add(p);
                    closePool(p, now);
                    enter(m, p, now);
                    p.trios++;
                    note(Kind.TRIO, p, "");
                    for (Runner x : m.members) if (x != p) note(Kind.TRIO_JOINED, x, p.name);
                    continue;
                }
            }
            if (waited >= rules.waitForPartner() * 1000L && p.solo == null) {
                Spot s = spot(p);
                if (s != null) {
                    p.emptyAcc += Math.max(0, now - p.waitSince);
                    p.solo = s;
                    p.soloSince = now;
                    p.solos++;
                    note(Kind.SOLO, p, "");
                } else if (!p.looked) {
                    p.looked = true;
                    note(Kind.LOOKING, p, "");
                }
            }
        }
    }

    /** A pair on its way that a third may join: made lately, nobody there yet, nobody met, the station not seen, and not much farther for the third. */
    private Meeting trio(Runner p, long now, boolean stationsFull) {
        Meeting best = null;
        double bestCost = Double.MAX_VALUE;
        for (Place pl : places) {
            Meeting m = pl.meeting;
            if (m == null || m.members.size() != 2 || m.together() || m.open() || !m.arrived.isEmpty()) continue;
            if (now - m.created > rules.trioWindow() * 1000L || p.visited.contains(pl.def.id())) continue;
            boolean ok = true;
            for (Runner x : m.members) if (!allowed(p, x, now, false) || p.timesMet(x.id) > 0) ok = false;
            if (!ok) continue;
            double d = p.pos == null ? 1e6 : p.pos.distance(pl.def.pos());
            double theirs = 0;
            for (Runner x : m.members) theirs = Math.max(theirs, x.pos == null ? 0 : x.pos.distance(pl.def.pos()));
            // a longer way is worth it when no station is free anyway
            if (stationsFull ? d > theirs * 2 + 96 : d > theirs * 1.5 + 48) continue;
            if (d < bestCost) {
                bestCost = d;
                best = m;
            }
        }
        return best;
    }

    /**
     * The nearest spot of a little task within reach that the player has not done and nobody
     * else is at; where the data has none near, a spot made up 15 to 35 blocks away, which the
     * server marks with a trace in the snow only that player sees.
     */
    private Spot spot(Runner p) {
        Spot s = dataSpot(p);
        if (s != null || p.pos == null) return s;
        double a = random.nextDouble() * Math.PI * 2, d = 15 + random.nextDouble() * 20;
        Pos at = ground.apply(new Pos(p.pos.dim(), p.pos.x() + Math.cos(a) * d, p.pos.y(), p.pos.z() + Math.sin(a) * d));
        return at == null ? null : new Spot("~" + ++made, at, null);
    }

    private Spot dataSpot(Runner p) {
        if (p.pos == null) return null;
        Set<String> busy = new HashSet<>();
        for (Runner r : runners.values()) if (r.solo != null) busy.add(r.solo.id());
        Spot best = null;
        double bestD = rules.soloRadius();
        for (Spot s : data.spots()) {
            if (p.soloDone.contains(s.id()) || busy.contains(s.id())) continue;
            double d = p.pos.distance(s.pos());
            // not one the player is standing on: it has to be looked for
            if (d < 6 || d > bestD) continue;
            bestD = d;
            best = s;
        }
        return best;
    }

    private void soloTick(Runner r, long now) {
        boolean found = r.pos != null && r.pos.within(r.solo.pos(), 3);
        if (!found && now - r.soloSince <= rules.soloMax() * 1000L) return;
        String id = r.solo.id();
        r.soloDone.add(id);
        r.solo = null;
        r.waitSince = now;
        note(found ? Kind.SOLO_DONE : Kind.SOLO_OVER, r, id);
    }

    /**
     * The station for these players: free, seen by none of them, among the ones used least
     * lately (so the evening goes round all of them), and of those the one the farthest of
     * them reaches soonest with the least difference between them. When none is left that
     * nobody has seen and they waited long enough, one they saw before (another riddle).
     */
    private Place choosePlace(List<Runner> who, long now, boolean force) {
        List<Place> cands = new ArrayList<>();
        for (Place p : places) {
            if (p.meeting != null) continue;
            boolean seen = false;
            for (Runner r : who) if (r.visited.contains(p.def.id())) seen = true;
            if (!seen) cands.add(p);
        }
        if (cands.isEmpty()) {
            boolean waited = force;
            if (!waited) {
                waited = true;
                for (Runner r : who) if (now - r.freeSince < rules.revisitAfter() * 1000L) waited = false;
            }
            if (!waited) return null;
            int fewest = Integer.MAX_VALUE;
            for (Place p : places) {
                if (p.meeting != null) continue;
                int n = 0;
                for (Runner r : who) if (r.visited.contains(p.def.id())) n++;
                if (n < fewest) {
                    fewest = n;
                    cands.clear();
                }
                if (n == fewest) cands.add(p);
            }
            if (cands.isEmpty()) return null;
        }
        // the least lately used third, all of those used equally lately included
        List<Long> times = new ArrayList<>();
        for (Place p : cands) times.add(p.lastUsed);
        times.sort(null);
        long limit = times.get(Math.min(times.size() - 1, Math.max(1, (cands.size() + 2) / 3) - 1));
        Place best = null;
        double bestCost = Double.MAX_VALUE;
        for (Place p : cands) {
            if (p.lastUsed > limit) continue;
            double far = 0, near = Double.MAX_VALUE;
            for (Runner r : who) {
                double d = r.pos == null ? 0 : r.pos.distance(p.def.pos());
                far = Math.max(far, d);
                near = Math.min(near, d);
            }
            double cost = far + (far - near);
            if (cost < bestCost) {
                bestCost = cost;
                best = p;
            }
        }
        return best;
    }

    private void form(Place p, List<Runner> who, long now) {
        // the riddles go round, so a stream that showed one does not give away the next pair's; one a player had before is skipped
        int count = p.def.riddles().size(), riddle = Math.floorMod(p.uses + p.offset, count);
        for (int k = 0; k < count; k++) {
            int c = Math.floorMod(p.uses + p.offset + k, count);
            boolean seen = false;
            for (Runner r : who) if (r.riddles.contains(p.def.id() + "#" + c)) seen = true;
            if (!seen) {
                riddle = c;
                break;
            }
        }
        Meeting m = new Meeting(++meetings, p, now, riddle);
        p.meeting = m;
        p.uses++;
        p.lastUsed = now;
        // the piece of the first role goes to whoever had it least, so the work is shared out over the evening
        List<Runner> order = new ArrayList<>(who);
        order.sort(Comparator.<Runner>comparingInt(r -> r.firstRole).thenComparing(r -> r.id));
        for (Runner r : order) {
            closePool(r, now);
            enter(m, r, now);
        }
        for (Runner r : who) note(Kind.PAIRED, r, "");
    }

    private void enter(Meeting m, Runner r, long now) {
        int role = m.members.size();
        m.members.add(r);
        m.roles.put(r.id, role);
        if (role == 0) r.firstRole++;
        m.clues.put(r.id, Math.floorMod(m.place.uses + m.place.offset + role, Math.max(1, m.place.def.clues().size())));
        m.joined.put(r.id, now);
        r.riddles.add(m.place.def.id() + "#" + m.riddle);
        double d = r.pos == null ? 0 : r.pos.distance(m.place.def.pos());
        m.due.put(r.id, now + (long) (Math.min(d, 2000) / rules.walkSpeed() * 1000));
        r.meeting = m;
        r.solo = null;
    }

    private void note(Kind kind, Runner r, String text) {
        notes.add(new Note(kind, r.id, text));
    }

    // ---- what survives a restart ----

    /** Who met whom, which stations each saw and what each did: enough to go on after a restart with everybody free. */
    public JsonObject save(long now) {
        JsonObject o = new JsonObject();
        o.addProperty("phase", phase.name());
        o.addProperty("meetings", meetings);
        o.addProperty("pieces", pieces);
        o.addProperty("finale_since", finaleSince);
        JsonArray rs = new JsonArray();
        for (Runner r : runners.values()) {
            JsonObject x = new JsonObject();
            x.addProperty("id", r.id);
            x.addProperty("name", r.name);
            JsonObject met = new JsonObject();
            r.met.forEach(met::addProperty);
            x.add("met", met);
            JsonArray v = new JsonArray();
            r.visited.forEach(v::add);
            x.add("visited", v);
            JsonArray sd = new JsonArray();
            r.soloDone.forEach(sd::add);
            x.add("solo_done", sd);
            JsonArray rd = new JsonArray();
            r.riddles.forEach(rd::add);
            x.add("riddles", rd);
            x.addProperty("solved", r.solved);
            x.addProperty("helped", r.helped);
            x.addProperty("first_role", r.firstRole);
            x.addProperty("solos", r.solos);
            x.addProperty("trios", r.trios);
            x.addProperty("finale", r.finale);
            x.addProperty("delivered", r.delivered);
            x.addProperty("piece", r.piece);
            rs.add(x);
        }
        o.add("runners", rs);
        JsonObject ps = new JsonObject();
        for (Place p : places) {
            JsonObject x = new JsonObject();
            x.addProperty("uses", p.uses);
            x.addProperty("last_used", p.lastUsed);
            ps.add(p.def.id(), x);
        }
        o.add("stations", ps);
        JsonArray nv = new JsonArray();
        never.forEach(nv::add);
        o.add("never", nv);
        return o;
    }

    /** Takes back what save wrote; everybody is offline until they are seen again. */
    public void restore(JsonObject o) {
        phase = Phase.valueOf(o.get("phase").getAsString());
        meetings = o.get("meetings").getAsInt();
        pieces = o.has("pieces") ? o.get("pieces").getAsInt() : 0;
        finaleSince = o.has("finale_since") ? o.get("finale_since").getAsLong() : -1;
        runners.clear();
        for (JsonElement e : o.getAsJsonArray("runners")) {
            JsonObject x = e.getAsJsonObject();
            Runner r = new Runner(x.get("id").getAsString(), x.get("name").getAsString());
            r.online = false;
            x.getAsJsonObject("met").entrySet().forEach(m -> r.met.put(m.getKey(), m.getValue().getAsInt()));
            x.getAsJsonArray("visited").forEach(v -> r.visited.add(v.getAsString()));
            if (x.get("solo_done") instanceof JsonArray sd) sd.forEach(v -> r.soloDone.add(v.getAsString()));
            if (x.get("riddles") instanceof JsonArray rd) rd.forEach(v -> r.riddles.add(v.getAsString()));
            r.solved = x.get("solved").getAsInt();
            r.helped = x.get("helped").getAsInt();
            r.firstRole = x.get("first_role").getAsInt();
            r.solos = x.has("solos") ? x.get("solos").getAsInt() : 0;
            r.trios = x.has("trios") ? x.get("trios").getAsInt() : 0;
            r.finale = x.get("finale").getAsBoolean();
            r.delivered = x.get("delivered").getAsBoolean();
            r.piece = x.get("piece").getAsInt();
            runners.put(r.id, r);
        }
        if (o.get("stations") instanceof JsonObject ps) {
            for (Place p : places) {
                if (!(ps.get(p.def.id()) instanceof JsonObject x)) continue;
                p.uses = x.get("uses").getAsInt();
                p.lastUsed = x.get("last_used").getAsLong();
            }
        }
        never.clear();
        if (o.get("never") instanceof JsonArray nv) nv.forEach(v -> never.add(v.getAsString()));
    }
}
