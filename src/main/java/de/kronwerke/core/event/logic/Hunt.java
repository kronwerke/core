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

import de.kronwerke.core.event.logic.EventData.Riddle;
import de.kronwerke.core.event.logic.EventData.Rules;
import de.kronwerke.core.event.logic.EventData.Station;

/**
 * The scavenger hunt as a machine without a game (docs/EVENT.md). The stations are boxes far
 * apart in a void world, and the players travel between them by train. At every station two
 * players meet (three when one would be left over) and solve a puzzle each holds a piece of;
 * solving opens the train's door, both step in, and the train takes them away. While it rides,
 * everybody in it is paired anew with somebody free they have not met, the one free longest
 * first. The train arrives when every rider has a partner (and at least the minimum ride is
 * over): each steps out at their own next station, at about the moment their new partner
 * does. The finale brings every train to the lobby, where the treasure opens when everybody
 * has brought their last piece.
 *
 * Where a player is, the machine decides (the lobby, a station, a train) and the server
 * carries out: it moves the players and tells the machine whether a boarding player stands
 * in the car. Time is the evening's own clock in milliseconds, which stands while the
 * evening is paused; the server passes it in, the tests make it up. What happens is told as
 * notes, which the server turns into teleports, doors, lines, sounds and what each game shows.
 */
public final class Hunt {
    public enum Phase { ARRIVE, SPREAD, FINALE, DONE }

    /** What a player is doing, as the screen and the status name it. */
    public enum State { FREE, BOARD, RIDE, WAIT, TOGETHER, FINALE, DELIVERED, OFFLINE }

    public enum Kind {
        /** a new partner and the station where both get out */
        PAIRED,
        /** the player joins a pair, making three */
        TRIO,
        /** a third player joins the pair */
        TRIO_JOINED,
        /** step into the train: the door is open (text: "lobby" or the station) */
        BOARD,
        /** the train leaves: from the car of text's place ("lobby" or a station, then "|" and the travel car, -1 for none) */
        DEPART,
        /** the train arrives: from travel car (text before "|") to the car of the place after it ("lobby" or a station) */
        ARRIVE,
        /** everybody is there: the door opens and the pieces are shown */
        TOGETHER,
        HINT_READY,
        HINT,
        /** an answer that is not it; text is the answer and who gave it */
        WRONG,
        SOLVED,
        /** the time ran out: the solution is shown and the station counts as solved with help */
        SOLUTION,
        /** the group goes on without the solution: everybody in it said so */
        SKIPPED,
        /** from now on the group can go on without the solution */
        SKIP_READY,
        /** a partner wants to go on: text is their name */
        SKIP_WISH,
        /** the partner did not come or left; the player rides on and gets somebody else */
        PARTNER_LOST,
        /** the player did not get there in time and gets somebody else */
        TOO_LATE,
        /** nobody free: the train rides on until somebody is */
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
        EventData.Pos pos;
        long freeSince, poolSince, lastActive;
        Meeting meeting;
        /** Where the player is: at a station (its box or its car), in the lobby, in a train. */
        Place at;
        boolean lobby = true;
        Ride ride;
        long rideSince, readySince = -1, atSince;
        boolean inCar, looked, pooled;
        final Map<String, Integer> met = new LinkedHashMap<>();
        final Set<String> visited = new LinkedHashSet<>();
        /** "station#riddle" for every riddle the player was given: one seen is not given again. */
        final Set<String> riddles = new HashSet<>();
        int solved, helped, firstRole, trios;
        /** The family and difficulty of the last station, for the order of the next. */
        String lastFamily = "";
        int lastDifficulty;
        boolean finale, delivered;
        int piece = -1;
        /** How long each time without a partner lasted, each ride, and each wait in a car for the partner. */
        final List<Long> pools = new ArrayList<>(), rides = new ArrayList<>(), waits = new ArrayList<>();

        Runner(String id, String name) {
            this.id = id;
            this.name = name;
        }

        public boolean online() {
            return online;
        }

        public EventData.Pos pos() {
            return pos;
        }

        public Meeting meeting() {
            return meeting;
        }

        /** The station the player is at (in its box or its car), or null. */
        public Place at() {
            return at;
        }

        public boolean inLobby() {
            return lobby;
        }

        public Ride ride() {
            return ride;
        }

        public long rideSince() {
            return rideSince;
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

        public List<Long> rides() {
            return rides;
        }

        public List<Long> waits() {
            return waits;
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
        final Map<String, Integer> roles = new HashMap<>();
        final int riddle;
        final Puzzle puzzle;
        long together = -1;
        /** How many hints are there to take, how many were taken; when the last wrong answer came. */
        int hintsReady, hintsTaken;
        long lastWrong = Long.MIN_VALUE / 2;
        /** Wrong answers so far: from the third on the wait is longer. */
        int wrong;
        /** Who wants to go on without the solution; whether the group was told that it can. */
        final Set<String> skip = new HashSet<>();
        boolean skipTold;

        Meeting(int number, Place place, long created, int riddle, Puzzle puzzle) {
            this.number = number;
            this.place = place;
            this.created = created;
            this.riddle = riddle;
            this.puzzle = puzzle;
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
            return puzzle.riddle;
        }

        public Puzzle puzzle() {
            return puzzle;
        }

        public int riddleIndex() {
            return riddle;
        }

        /** Which piece of the riddle the player holds. */
        public int role(String id) {
            return roles.getOrDefault(id, 0);
        }

        /** A hint waits to be taken. */
        public boolean hintReady() {
            return hintsReady > hintsTaken;
        }

        public int hintsTaken() {
            return hintsTaken;
        }

        public int hintsReady() {
            return hintsReady;
        }

        public boolean hintTaken() {
            return hintsTaken > 0;
        }

        /** Whether the player said they want to go on without the solution. */
        public boolean wantsSkip(String id) {
            return skip.contains(id);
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

    /**
     * A train: the players who boarded together (the pair that solved a station, the pair that
     * starts from the lobby), from where, and which travel car it runs in. It waits with its door
     * open until all are in, then rides until each has a new partner and steps out.
     */
    public static final class Ride {
        public final int number;
        /** Where it leaves from: a station, or null for the lobby. */
        public final Place from;
        final List<Runner> members = new ArrayList<>();
        final long created;
        boolean boarding = true;
        long departed = -1;
        int car = -1;

        Ride(int number, Place from, long created) {
            this.number = number;
            this.from = from;
            this.created = created;
        }

        public List<Runner> members() {
            return members;
        }

        public boolean boarding() {
            return boarding;
        }

        public long created() {
            return created;
        }

        public long departed() {
            return departed;
        }

        /** The travel car, -1 when it rides without one (none was free or none is there). */
        public int car() {
            return car;
        }

        public String fromId() {
            return from == null ? "lobby" : from.def.id();
        }
    }

    private EventData data;
    private Rules rules;
    private final Map<String, Runner> runners = new LinkedHashMap<>();
    private final List<Place> places = new ArrayList<>();
    private final List<Ride> rides = new ArrayList<>();
    private final Set<String> never = new HashSet<>();
    private final List<Note> notes = new ArrayList<>();
    /** The puzzle each player solved (or was shown) last, with their piece: the book fills its solution with the visit's values. */
    private final Map<String, Puzzle> lastPuzzle = new HashMap<>();
    private final Map<String, Integer> lastRole = new HashMap<>();
    private final Random random;
    private Phase phase = Phase.ARRIVE;
    private int meetings, pieces, rideCount;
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
            if (r.at != null) {
                Place now = place(r.at.def.id());
                // a station that went away: the player is fetched by the next train from where they stand
                r.at = now;
                if (now == null && r.ride == null) r.lobby = true;
            }
            Meeting m = r.meeting;
            if (m == null) continue;
            Place now = place(m.place.def.id());
            if (now == null || m.riddle >= now.def.riddles().size()) {
                // the station or its riddle went away under the meeting: everybody gets a new partner
                for (Runner x : List.copyOf(m.members)) {
                    x.meeting = null;
                    free(x, 0);
                }
            } else {
                m.place = now;
                now.meeting = m;
            }
        }
        for (Ride ride : rides) {
            if (ride.car >= data.trains().cars().size()) ride.car = -1;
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

    public List<Ride> rides() {
        return rides;
    }

    public int meetingsSoFar() {
        return meetings;
    }

    public int ridesSoFar() {
        return rideCount;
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
        if (r.ride != null) return r.ride.boarding ? State.BOARD : State.RIDE;
        if (r.at != null) {
            if (r.meeting != null && r.meeting.place == r.at) return r.meeting.together() ? State.TOGETHER : State.WAIT;
            return State.BOARD;
        }
        if (r.finale) return State.FINALE;
        if (phase == Phase.SPREAD) return State.BOARD;
        return State.FREE;
    }

    /** The others of the player's meeting. */
    public List<Runner> partners(Runner r) {
        if (r.meeting == null) return List.of();
        List<Runner> out = new ArrayList<>(r.meeting.members);
        out.remove(r);
        return out;
    }

    /** The others in the player's train. */
    public List<Runner> fellows(Runner r) {
        if (r.ride == null) return List.of();
        List<Runner> out = new ArrayList<>(r.ride.members);
        out.remove(r);
        return out;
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

    /**
     * A player comes (the first time, or back): into the lobby, where the server puts them, and
     * from there by the next train; in the finale they stay in the lobby with their piece.
     */
    public Runner join(String id, String name, EventData.Pos pos, long now) {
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
        r.at = null;
        r.ride = null;
        r.lobby = true;
        r.inCar = false;
        if (phase == Phase.FINALE && !r.delivered) toFinale(r, now);
        else if (!r.finale) free(r, now);
        return r;
    }

    /** A player leaves: out of their train and their meeting, whose others go on or get somebody else. */
    public void leave(String id, long now) {
        Runner r = runners.get(id);
        if (r == null || !r.online) return;
        closePool(r, now);
        r.online = false;
        leaveRide(r);
        r.at = null;
        r.lobby = false;
        Meeting m = r.meeting;
        if (m != null) drop(m, List.of(r), now);
    }

    /** Where the player is and whether they moved lately (not away from the keyboard). */
    public void move(String id, EventData.Pos pos, boolean active, long now) {
        Runner r = runners.get(id);
        if (r == null) return;
        r.pos = pos;
        r.active = active;
        if (active) r.lastActive = now;
    }

    /** Whether a player whose train waits stands inside its car; the server tells it every second. */
    public void inCar(String id, boolean in) {
        Runner r = runners.get(id);
        if (r != null) r.inCar = in;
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

    /** Everybody heads for the lobby: no new meetings; pairs that are together finish, the others ride there straight away. */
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
        // whoever was about to leave the lobby stays: the finale is there
        for (Ride x : List.copyOf(rides)) {
            if (!x.boarding || x.from != null) continue;
            for (Runner r : x.members) {
                r.ride = null;
                r.lobby = true;
            }
            rides.remove(x);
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

    /** Back to before the start, with nobody met and every station unused; the players stay, in the lobby. */
    public void reset(long now) {
        phase = Phase.ARRIVE;
        finaleSince = -1;
        meetings = 0;
        pieces = 0;
        rides.clear();
        for (Place p : places) {
            p.meeting = null;
            p.uses = 0;
            p.lastUsed = Long.MIN_VALUE;
        }
        runners.values().removeIf(r -> !r.online);
        for (Runner r : runners.values()) {
            r.meeting = null;
            r.ride = null;
            r.at = null;
            r.lobby = true;
            r.met.clear();
            r.visited.clear();
            r.riddles.clear();
            r.solved = r.helped = r.firstRole = r.trios = 0;
            r.finale = r.delivered = false;
            r.piece = -1;
            r.pools.clear();
            r.rides.clear();
            r.waits.clear();
            free(r, now);
        }
        notes.clear();
    }

    // ---- what players do ----

    public enum Answer { RIGHT, WRONG, NOT_TOGETHER, NO_STATION, NOT_IN_BOOK, COOLDOWN }

    /** Milliseconds after a wrong answer before the next one counts; four times that after the third. */
    public static final long COOLDOWN = 5000;

    public Answer answer(String id, String text, long now) {
        Runner r = runners.get(id);
        if (r == null || r.meeting == null) return Answer.NO_STATION;
        Meeting m = r.meeting;
        if (!m.together()) return Answer.NOT_TOGETHER;
        if (m.riddle().type() != EventData.Type.ANSWER) return Answer.NOT_IN_BOOK;
        // after a wrong answer the group waits a moment, so a small answer space is not simply tried through
        if (now - m.lastWrong < (m.wrong < 3 ? COOLDOWN : COOLDOWN * 4)) return Answer.COOLDOWN;
        if (m.puzzle.answer(text)) {
            solve(m, now, false);
            return Answer.RIGHT;
        }
        m.lastWrong = now;
        m.wrong++;
        for (Runner x : m.members) notes.add(new Note(Kind.WRONG, x.id, r.name + ": " + text));
        return Answer.WRONG;
    }

    /** A button or lever of a station was used; true when that solved its puzzle. */
    public boolean press(String station, String anchor, long now) {
        Meeting m = playing(station);
        if (m == null || !m.puzzle.press(anchor, now)) return false;
        solve(m, now, false);
        return true;
    }

    /** The pressure plates of a station that are down right now; true when that solved its puzzle. */
    public boolean plates(String station, Set<String> down, long now) {
        Meeting m = playing(station);
        if (m == null || !m.puzzle.plates(down)) return false;
        solve(m, now, false);
        return true;
    }

    /** The item of a station's puzzle reached its target; true when that solved it. */
    public boolean delivered(String station, long now) {
        Meeting m = playing(station);
        if (m == null || m.riddle().type() != EventData.Type.ITEM) return false;
        solve(m, now, false);
        return true;
    }

    /** The conditions of a station's puzzle held (as long as asked); true when that solved it. */
    public boolean held(String station, long now) {
        Meeting m = playing(station);
        if (m == null || m.riddle().type() != EventData.Type.CONDITIONS) return false;
        solve(m, now, false);
        return true;
    }

    public enum Skip { NO_STATION, TOO_EARLY, WAITING, DONE }

    /** Seconds until the group may go on without the solution: 0 when it may, -1 when it never may (skip_after 0). */
    public long skipIn(Meeting m, long now) {
        if (rules.skipAfter() <= 0) return -1;
        return Math.max(0, (rules.skipAfter() * 1000L - (now - m.together) + 999) / 1000);
    }

    /**
     * The way out of every riddle: a player wants to go on, whatever the box thinks of what they
     * did. It happens once everybody of the group who is at the keyboard wants it, and counts as
     * solved with help, so no riddle that does not see it was solved can hold anybody.
     */
    public Skip skip(String id, long now) {
        Runner r = runners.get(id);
        if (r == null || r.meeting == null || !r.meeting.together()) return Skip.NO_STATION;
        Meeting m = r.meeting;
        if (skipIn(m, now) != 0) return Skip.TOO_EARLY;
        boolean first = m.skip.add(id);
        for (Runner x : m.members) {
            if (m.skip.contains(x.id) || !x.online || !x.active) continue;
            if (first) for (Runner y : m.members) if (y != r && !m.skip.contains(y.id)) note(Kind.SKIP_WISH, y, r.name);
            return Skip.WAITING;
        }
        finish(m, now, true, Kind.SKIPPED);
        return Skip.DONE;
    }

    /** An admin ends the puzzle of a station as solved; false when none is played there. */
    public boolean solveNow(String station, long now) {
        Meeting m = playing(station);
        if (m == null) return false;
        solve(m, now, false);
        return true;
    }

    /** The meeting at the station whose puzzle is being played, or null. */
    public Meeting playing(String station) {
        Place p = place(station);
        return p == null || p.meeting == null || !p.meeting.together() ? null : p.meeting;
    }

    /** The hint, once the time for it has come; shown to everybody at the station. */
    public boolean hint(String id) {
        Runner r = runners.get(id);
        if (r == null || r.meeting == null || r.meeting.hintsReady == 0) return false;
        Meeting m = r.meeting;
        if (m.hintsTaken < m.hintsReady) {
            m.hintsTaken++;
            for (Runner x : m.members) note(Kind.HINT, x, String.valueOf(m.hintsTaken - 1));
        }
        return true;
    }

    /**
     * An admin pairs two players by hand: whatever they were doing is let go, and they are sent
     * to a station even if they met before. Returns null when it worked, else why not.
     */
    public String force(String a, String b, long now) {
        return force(a, b, null, now);
    }

    /** The same, at a station that is named (null: the one that fits best); for trying one out. */
    public String force(String a, String b, String station, long now) {
        Place named = station == null ? null : place(station);
        if (station != null && named == null) return "no station " + station;
        if (named != null && (named.meeting != null || occupied(named))) return "station " + station + " is in use";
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
        Place p = named != null ? named : choosePlace(List.of(x, y), now, true);
        if (p == null) return "no station is free";
        form(p, List.of(x, y), now);
        return null;
    }

    /** These players together at the station at once, without a train: somebody tries it out. Returns null when it worked, else why not. */
    public String visit(List<String> ids, String station, long now) {
        Place p = place(station);
        if (p == null) return "no station " + station;
        if (p.meeting != null || occupied(p)) return "station " + station + " is in use";
        if (phase != Phase.SPREAD) return "the hunt is not running";
        List<Runner> who = new ArrayList<>();
        for (String id : ids) {
            Runner r = runners.get(id);
            if (r == null || !r.online) return "not online";
            if (r.meeting != null) return r.name + " is at a station already";
            who.add(r);
        }
        // the first one named gets the first part, the second the second
        for (int i = 0; i < who.size(); i++) who.get(i).firstRole = i;
        form(p, who, now);
        for (Runner r : who) {
            leaveRide(r);
            r.lobby = false;
            r.inCar = false;
            r.at = p;
            r.atSince = now;
            p.meeting.arrived.put(r.id, now);
            note(Kind.ARRIVE, r, "-1|" + station);
        }
        return null;
    }

    /** Nobody is paired by the hunt itself, only by force (the server's own test run). */
    public boolean manual;

    /** One round of pairing now, as if everybody without a partner had waited long enough for a repeat or a station twice. */
    public int forceRound(long now) {
        int before = meetings;
        pair(now, true);
        return meetings - before;
    }

    // ---- the clock ----

    public void tick(long now) {
        if (phase == Phase.ARRIVE || phase == Phase.DONE) return;
        if (phase == Phase.SPREAD) {
            if (!manual) pair(now, false);
            if (rules.finaleAt() > 0 && now >= rules.finaleAt() * 60_000L) finale(now);
        }
        for (Runner r : runners.values()) {
            if (!r.online) continue;
            if (phase == Phase.FINALE && r.meeting == null && !r.finale) toFinale(r, now);
        }
        boardings(now);
        departures(now);
        arrivals(now);
        for (Place p : places) {
            Meeting m = p.meeting;
            if (m != null) meeting(m, now);
        }
        if (phase == Phase.FINALE) {
            EventData.Pos t = data.treasure().pos();
            for (Runner r : runners.values()) {
                if (!r.online || !r.finale || r.delivered || r.ride != null || r.at != null || t == null || r.pos == null) continue;
                if (r.pos.within(t, data.treasure().radius())) {
                    r.delivered = true;
                    note(Kind.DELIVERED, r, "");
                }
            }
            // the evening's end opens it anyway: somebody stuck or gone does not keep it shut for everybody
            if (everybodyDelivered() || (rules.minutes() > rules.finaleAt() && now >= rules.minutes() * 60_000L)) open(now);
        }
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

    // ---- the trains ----

    /** Whether the player has to leave where they are: the lobby while the hunt runs, a station that is not theirs (any more). */
    private boolean mustLeave(Runner r) {
        if (!r.online || r.ride != null) return false;
        if (r.at != null) return r.meeting == null || r.meeting.place != r.at;
        return r.lobby && phase == Phase.SPREAD && !r.finale;
    }

    /** Whoever has to leave gets a train: the one waiting at their station, or the one of their pair in the lobby, or a new one. */
    private void boardings(long now) {
        for (Runner r : runners.values()) {
            if (!mustLeave(r)) continue;
            Ride ride = null;
            for (Ride x : rides) {
                if (!x.boarding) continue;
                if (r.at != null && x.from == r.at) ride = x;
                // in the lobby each pair has a train of its own: everybody stands on the same platform
                if (r.at == null && x.from == null && r.meeting != null) {
                    for (Runner y : x.members) if (y.meeting == r.meeting) ride = x;
                }
                if (ride != null) break;
            }
            if (ride == null) {
                ride = new Ride(++rideCount, r.at, now);
                rides.add(ride);
            }
            ride.members.add(r);
            r.ride = ride;
            r.inCar = false;
            note(Kind.BOARD, r, ride.fromId());
        }
    }

    /** A waiting train leaves when all are in its car, or when the time to board is over (the others are taken along). */
    private void departures(long now) {
        for (Ride ride : List.copyOf(rides)) {
            if (!ride.boarding) continue;
            ride.members.removeIf(r -> {
                if (r.online) return false;
                r.ride = null;
                return true;
            });
            if (ride.members.isEmpty()) {
                rides.remove(ride);
                continue;
            }
            boolean all = true;
            for (Runner r : ride.members) if (!r.inCar) all = false;
            long limit = (ride.from == null ? rules.lobbyBoardTimeout() : rules.boardTimeout()) * 1000L;
            if (!all && now - ride.created < limit) continue;
            ride.boarding = false;
            ride.departed = now;
            ride.car = freeCar();
            for (Runner r : ride.members) {
                r.at = null;
                r.lobby = false;
                r.rideSince = now;
                r.readySince = -1;
                r.inCar = false;
                note(Kind.DEPART, r, ride.fromId() + "|" + ride.car);
            }
        }
    }

    /** The lowest travel car no train runs in, or -1. */
    private int freeCar() {
        int cars = data.trains().cars().size();
        boolean[] used = new boolean[cars];
        for (Ride x : rides) if (!x.boarding && x.car >= 0 && x.car < cars) used[x.car] = true;
        for (int i = 0; i < cars; i++) if (!used[i]) return i;
        return -1;
    }

    /**
     * Who gets out. A rider is ready once the minimum ride is over and they have a partner,
     * and either everybody in their train has one too, or their partner already waits at the
     * station, or the ride took long enough. A ready rider gets out as soon as their partners
     * are ready too (or there), so both step out at about the same moment; whose partners take
     * too long gets out anyway and waits in the car. In the finale every train goes to the lobby.
     */
    private void arrivals(long now) {
        List<Runner> riding = new ArrayList<>();
        for (Ride ride : rides) if (!ride.boarding) riding.addAll(ride.members);
        for (Runner r : riding) {
            boolean ready = ready(r, now);
            if (ready && r.readySince < 0) r.readySince = now;
            if (!ready) r.readySince = -1;
        }
        // whose new partners are all ready and wait in their trains for them does not keep them waiting for a train mate
        for (Runner r : riding) {
            Meeting m = r.meeting;
            if (r.readySince >= 0 || m == null || m.arrived(r.id) || r.finale || now - r.rideSince < rules.minRide() * 1000L) continue;
            boolean all = true;
            for (Runner p : m.members) if (p != r && !m.arrived(p.id) && (p.ride == null || p.ride.boarding || p.readySince < 0)) all = false;
            if (all) r.readySince = now;
        }
        for (Runner r : riding) {
            Ride ride = r.ride;
            if (ride == null) continue;
            long ridden = now - r.rideSince;
            if (r.finale || phase == Phase.FINALE) {
                if (ridden >= rules.minRide() * 1000L) {
                    getOut(r, ride, now);
                    r.lobby = true;
                    note(Kind.ARRIVE, r, ride.car + "|lobby");
                }
                continue;
            }
            if (r.readySince < 0) continue;
            Meeting m = r.meeting;
            boolean partners = true;
            for (Runner p : m.members) {
                if (p == r || m.arrived(p.id)) continue;
                if (p.ride == null || p.ride.boarding || p.readySince < 0) partners = false;
            }
            if (!partners && now - r.readySince < rules.holdMax() * 1000L) continue;
            getOut(r, ride, now);
            r.at = m.place;
            r.atSince = now;
            m.arrived.put(r.id, now);
            note(Kind.ARRIVE, r, ride.car + "|" + m.place.def.id());
        }
    }

    private boolean ready(Runner r, long now) {
        Meeting m = r.meeting;
        if (m == null || m.arrived(r.id) || r.finale) return false;
        long ridden = now - r.rideSince;
        if (ridden < rules.minRide() * 1000L) return false;
        if (ridden >= rules.rideMax() * 1000L) return true;
        for (Runner p : m.members) if (p != r && m.arrived(p.id)) return true;
        for (Runner f : r.ride.members) if (f.online && f.meeting == null && !f.finale) return false;
        return true;
    }

    private void getOut(Runner r, Ride ride, long now) {
        ride.members.remove(r);
        r.ride = null;
        r.readySince = -1;
        r.rides.add(now - r.rideSince);
        if (ride.members.isEmpty()) rides.remove(ride);
    }

    private void leaveRide(Runner r) {
        Ride ride = r.ride;
        if (ride == null) return;
        ride.members.remove(r);
        r.ride = null;
        if (ride.members.isEmpty()) rides.remove(ride);
    }

    // ---- the stations ----

    /** Seconds after the group is together when hint n (0 or 1) comes: the station's own time, else event.json's. */
    public int hintAt(Place p, int n) {
        EventData.Meta mt = p.def.meta();
        int own = n == 0 ? mt.hint1After() : mt.hint2After();
        return own >= 0 ? own : n == 0 ? rules.hintAfter() : rules.hint2After();
    }

    public int solutionAt(Place p) {
        return p.def.meta().solutionAfter() >= 0 ? p.def.meta().solutionAfter() : rules.solutionAfter();
    }

    private void meeting(Meeting m, long now) {
        if (!m.together()) {
            if (m.members.size() >= 2 && m.arrived.size() == m.members.size()) {
                m.together = now;
                for (Runner a : m.members) {
                    for (Runner b : m.members) if (a != b) a.met.merge(b.id, 1, Integer::sum);
                    a.waits.add(now - m.arrived.get(a.id));
                }
                for (Runner r : m.members) note(Kind.TOGETHER, r, "");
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
        if (m.hintsReady < m.riddle().hints().size() && m.hintsReady < 2 && now - m.together >= hintAt(m.place, m.hintsReady) * 1000L) {
            m.hintsReady++;
            for (Runner r : m.members) note(Kind.HINT_READY, r, String.valueOf(m.hintsReady - 1));
        }
        if (!m.skipTold && skipIn(m, now) == 0) {
            m.skipTold = true;
            for (Runner r : m.members) note(Kind.SKIP_READY, r, "");
        }
        if (now - m.together >= solutionAt(m.place) * 1000L) solve(m, now, true);
    }

    /** Players leave a meeting: they get somebody else, and whoever is left with nobody does too (riding on from the station). */
    private void drop(Meeting m, List<Runner> gone, long now) {
        for (Runner r : gone) {
            m.members.remove(r);
            m.arrived.remove(r.id);
            r.meeting = null;
            if (r.online) {
                free(r, now);
                note(Kind.TOO_LATE, r, "");
            }
        }
        if (m.members.size() >= 2) {
            fillRoles(m);
            return;
        }
        for (Runner r : List.copyOf(m.members)) {
            note(Kind.PARTNER_LOST, r, "");
            r.meeting = null;
            if (r.online) free(r, now);
        }
        release(m);
    }

    /** One of three left: the third takes the piece that is missing, or a riddle that wants an A and a B could never be solved again. */
    private static void fillRoles(Meeting m) {
        for (int want = 0; want < 2; want++) {
            Runner third = null;
            boolean there = false;
            for (Runner r : m.members) {
                int role = m.role(r.id);
                if (role == want) there = true;
                if (role >= 2) third = r;
            }
            if (!there && third != null) m.roles.put(third.id, want);
        }
    }

    /** The station is free again; whoever is still in the meeting leaves it. */
    private void release(Meeting m) {
        if (m.place.meeting == m) m.place.meeting = null;
        for (Runner r : m.members) if (r.meeting == m) r.meeting = null;
        m.members.clear();
    }

    private void solve(Meeting m, long now, boolean helped) {
        finish(m, now, helped, helped ? Kind.SOLUTION : Kind.SOLVED);
    }

    private void finish(Meeting m, long now, boolean helped, Kind kind) {
        Place p = m.place;
        p.meeting = null;
        for (Runner r : m.members) {
            r.visited.add(p.def.id());
            r.lastFamily = p.def.meta().family();
            r.lastDifficulty = p.def.meta().difficulty();
            if (helped) r.helped++;
            else r.solved++;
            lastPuzzle.put(r.id, m.puzzle());
            lastRole.put(r.id, m.role(r.id));
            r.meeting = null;
            note(kind, r, p.def.id() + "#" + m.riddle);
            if (phase == Phase.FINALE) toFinale(r, now);
            else free(r, now);
        }
        m.members.clear();
    }

    /** The puzzle the player solved last (null before the first). */
    public Puzzle lastPuzzle(String id) {
        return lastPuzzle.get(id);
    }

    public int lastRole(String id) {
        return lastRole.getOrDefault(id, 0);
    }

    private void toFinale(Runner r, long now) {
        closePool(r, now);
        if (r.finale) return;
        r.finale = true;
        r.piece = pieces++;
        note(Kind.FINALE, r, "");
    }

    // ---- the pool ----

    /** Without a partner since then. */
    private void free(Runner r, long since) {
        r.freeSince = since;
        r.poolSince = since;
        r.looked = false;
        r.pooled = phase != Phase.ARRIVE;
    }

    /** The time without a partner ends (paired, gone, the finale): it is counted. */
    private void closePool(Runner r, long now) {
        if (!r.pooled) return;
        r.pooled = false;
        r.pools.add(Math.max(0, now - r.poolSince));
        r.poolSince = now;
    }

    private boolean allowed(Runner a, Runner b, long now, boolean force) {
        if (never.contains(pairKey(a.name, b.name))) return false;
        if (a.timesMet(b.id) == 0) return true;
        if (force) return true;
        long need = rules.repeatAfter() * 1000L;
        if (now - a.freeSince < need || now - b.freeSince < need) return false;
        if (now - a.freeSince >= need * 3 / 2 && now - b.freeSince >= need * 3 / 2) return true;
        // somebody new to one of them is at a puzzle and free soon: worth the wait
        for (Runner x : runners.values()) {
            if (x.online && x.meeting != null && x.meeting.together() && (a.timesMet(x.id) == 0 || b.timesMet(x.id) == 0)) return false;
        }
        return true;
    }

    private List<Runner> pool() {
        List<Runner> pool = new ArrayList<>();
        for (Runner r : runners.values()) if (r.inPool() && r.active) pool.add(r);
        pool.sort(Comparator.<Runner>comparingLong(r -> r.freeSince).thenComparing(r -> r.id));
        return pool;
    }

    /** No new meeting this shortly before the finale: it would only be cut off by it. */
    static final long QUIET_BEFORE_FINALE = 180_000L;

    private void pair(long now, boolean force) {
        if (!force && rules.finaleAt() > 0 && now >= rules.finaleAt() * 60_000L - QUIET_BEFORE_FINALE) return;
        List<Runner> pool = pool();
        Set<Runner> taken = new HashSet<>();
        // pairs: the one free longest first, with the partner not met who is free longest; not two of the same train, they just met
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
        // whoever is left: with a pair that is not there yet, as a third; else the train rides on
        for (Runner p : pool) {
            if (taken.contains(p) || p.meeting != null) continue;
            long waited = now - p.freeSince;
            boolean stationsFull = true;
            for (Place pl : places) if (pl.meeting == null && !occupied(pl) && !p.visited.contains(pl.def.id())) stationsFull = false;
            if (force || waited >= rules.trioAfter() * 1000L || stationsFull) {
                Meeting m = trio(p, now);
                if (m != null) {
                    taken.add(p);
                    closePool(p, now);
                    enter(m, p, now);
                    m.puzzle.roles(m.members.size());
                    p.trios++;
                    note(Kind.TRIO, p, "");
                    for (Runner x : m.members) if (x != p) note(Kind.TRIO_JOINED, x, p.name);
                    continue;
                }
            }
            if (!p.looked && waited >= 5_000) {
                p.looked = true;
                note(Kind.LOOKING, p, "");
            }
        }
    }

    /** A pair a third may join: made lately, nobody there yet, nobody of it met (or long enough ago), the station not seen. The youngest first. */
    private Meeting trio(Runner p, long now) {
        Meeting best = null;
        for (Place pl : places) {
            Meeting m = pl.meeting;
            if (m == null || m.members.size() != 2 || m.together() || !m.arrived.isEmpty()) continue;
            if (now - m.created > rules.trioWindow() * 1000L || p.visited.contains(pl.def.id())) continue;
            boolean ok = true;
            for (Runner x : m.members) if (!allowed(p, x, now, false)) ok = false;
            if (!ok) continue;
            if (best == null || m.created > best.created) best = m;
        }
        return best;
    }

    /** Whether somebody still stands at the station or waits there for their train: nobody new is sent there before they left. */
    private boolean occupied(Place p) {
        for (Runner r : runners.values()) if (r.online && r.at == p) return true;
        for (Ride x : rides) if (x.boarding && x.from == p) return true;
        return false;
    }

    /**
     * The station for these players: free and empty, seen by none of them, and among those the
     * one used least lately (so the evening goes round all of them). When none is left that
     * nobody has seen and they waited long enough, one they saw before (another riddle).
     */
    private Place choosePlace(List<Runner> who, long now, boolean force) {
        List<Place> cands = new ArrayList<>();
        for (Place p : places) {
            if (p.meeting != null || occupied(p)) continue;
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
                if (p.meeting != null || occupied(p)) continue;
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
        cands.sort(Comparator.<Place>comparingInt(p -> penalty(p, who, now)).thenComparingLong(p -> p.lastUsed).thenComparingInt(p -> p.uses)
                .thenComparingInt(p -> p.offset));
        return cands.get(0);
    }

    /**
     * How badly a station fits the order of these players' evenings (docs/EVENT.md): the first
     * station an easy one, never the same family twice in a row, no two hard ones in a row, the
     * hardest not before the third station, and short ones late in the evening. Preferences
     * only: a station that is free beats a wait.
     */
    private int penalty(Place p, List<Runner> who, long now) {
        EventData.Meta mt = p.def.meta();
        int pen = 0;
        for (Runner r : who) {
            int done = r.solved + r.helped;
            if (done == 0 && mt.difficulty() > 2) pen += 3;
            if (done < 2 && mt.difficulty() >= 4) pen += 4;
            if (!mt.family().isEmpty() && mt.family().equals(r.lastFamily)) pen += 3;
            if (mt.difficulty() >= 3 && r.lastDifficulty >= 3) pen += 2;
        }
        if (now >= 60 * 60_000L && mt.minutes() > 5) pen += 2;
        return pen;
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
        Meeting m = new Meeting(++meetings, p, now, riddle, new Puzzle(p.def, p.def.riddles().get(riddle), who.size(), random));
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
        m.joined.put(r.id, now);
        r.riddles.add(m.place.def.id() + "#" + m.riddle);
        // boarding and the shortest ride: the partner who is there waits this long before the arrive timeout counts
        long ahead = (r.ride != null && !r.ride.boarding ? Math.max(0, rules.minRide() * 1000L - (now - r.rideSince))
                : rules.minRide() * 1000L + (r.lobby ? rules.lobbyBoardTimeout() : rules.boardTimeout()) * 1000L / 2);
        m.due.put(r.id, now + ahead);
        r.meeting = m;
    }

    private void note(Kind kind, Runner r, String text) {
        notes.add(new Note(kind, r.id, text));
    }

    // ---- what survives a restart ----

    /** Who met whom, which stations each saw and what each did: enough to go on after a restart with everybody in the lobby. */
    public JsonObject save(long now) {
        JsonObject o = new JsonObject();
        o.addProperty("phase", phase.name());
        o.addProperty("meetings", meetings);
        o.addProperty("pieces", pieces);
        o.addProperty("rides", rideCount);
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
            JsonArray rd = new JsonArray();
            r.riddles.forEach(rd::add);
            x.add("riddles", rd);
            x.addProperty("solved", r.solved);
            x.addProperty("helped", r.helped);
            x.addProperty("first_role", r.firstRole);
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

    /** Takes back what save wrote; everybody is offline until they are seen again, and comes back in the lobby. */
    public void restore(JsonObject o) {
        phase = Phase.valueOf(o.get("phase").getAsString());
        meetings = o.get("meetings").getAsInt();
        pieces = o.has("pieces") ? o.get("pieces").getAsInt() : 0;
        rideCount = o.has("rides") ? o.get("rides").getAsInt() : 0;
        finaleSince = o.has("finale_since") ? o.get("finale_since").getAsLong() : -1;
        runners.clear();
        rides.clear();
        for (Place p : places) p.meeting = null;
        for (JsonElement e : o.getAsJsonArray("runners")) {
            JsonObject x = e.getAsJsonObject();
            Runner r = new Runner(x.get("id").getAsString(), x.get("name").getAsString());
            r.online = false;
            r.lobby = false;
            x.getAsJsonObject("met").entrySet().forEach(m -> r.met.put(m.getKey(), m.getValue().getAsInt()));
            x.getAsJsonArray("visited").forEach(v -> r.visited.add(v.getAsString()));
            if (x.get("riddles") instanceof JsonArray rd) rd.forEach(v -> r.riddles.add(v.getAsString()));
            r.solved = x.get("solved").getAsInt();
            r.helped = x.get("helped").getAsInt();
            r.firstRole = x.get("first_role").getAsInt();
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
