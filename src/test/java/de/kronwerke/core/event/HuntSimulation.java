package de.kronwerke.core.event;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import com.google.gson.JsonPrimitive;

import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.EventData.Pos;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Hunt.Runner;
import de.kronwerke.core.event.logic.Hunt.State;

/**
 * An evening played through in a second: players who walk at their own pace, take their time
 * over a riddle (now and then a wrong answer, a hint, the solution), some come late, some
 * leave, one comes back, one is away from the keyboard for a while. What comes out is how many
 * different people each met and how long anybody stood about.
 */
final class HuntSimulation {
    record Plan(int players, int late, int stations, int minutes, long seed) {
    }

    record Result(Plan plan, List<Integer> partners, List<Integer> meetings, double poolMean, double poolMax, double emptyMean, double emptyMax,
            int repeats, int trios, int solos, int helped, int revisits, long openedAt, int meetingsTotal, String text) {
    }

    private static final double PATH = 1.3; // a walk on the ground is longer than the straight line

    static Result run(Plan plan) {
        Random rnd = new Random(plan.seed());
        // stations spread over a disc of 300 blocks around the treasure, at least 70 apart
        List<EventData.Station> stations = new ArrayList<>();
        List<EventData.Spot> spots = new ArrayList<>();
        while (stations.size() < plan.stations()) {
            double a = rnd.nextDouble() * Math.PI * 2, d = 80 + Math.sqrt(rnd.nextDouble()) * 220;
            Pos p = HuntTest.at(Math.cos(a) * d, Math.sin(a) * d);
            boolean near = false;
            for (EventData.Station s : stations) if (s.pos().distance(p) < 70) near = true;
            if (near) continue;
            EventData.Station base = HuntTest.station("s" + stations.size(), p.x(), p.z());
            stations.add(new EventData.Station(base.id(), base.name(), p, -1, List.of(new JsonPrimitive("a"), new JsonPrimitive("b")),
                    List.of(base.riddles().get(0), base.riddles().get(0), base.riddles().get(0))));
            // four little spots around every station, where players become free
            for (int k = 0; k < 4; k++) {
                double sa = rnd.nextDouble() * Math.PI * 2, sd = 12 + rnd.nextDouble() * 22;
                spots.add(new EventData.Spot(base.id() + "_" + k, HuntTest.at(p.x() + Math.cos(sa) * sd, p.z() + Math.sin(sa) * sd), new JsonPrimitive("x")));
            }
        }
        Hunt h = new Hunt(HuntTest.data(stations, spots), plan.seed());
        int n = plan.players();
        double[] speed = new double[n];
        double[] skill = new double[n];
        Pos[] pos = new Pos[n];
        for (int i = 0; i < n; i++) {
            speed[i] = (4.0 + rnd.nextDouble() * 1.6) / PATH;
            skill[i] = 0.7 + rnd.nextDouble() * 0.6;
            pos[i] = HuntTest.at(rnd.nextGaussian() * 6, rnd.nextGaussian() * 6);
        }
        // who comes late and when, who leaves for good, who leaves and comes back, who is away a while
        Map<Integer, Long> joinAt = new HashMap<>();
        for (int i = 0; i < n; i++) joinAt.put(i, i >= n - plan.late() ? (5 + (i - (n - plan.late())) * 9L) * 60_000 : -60_000L);
        int gone = n > 6 ? 3 : -1, back = n > 6 ? 4 : -1, afk = n > 6 ? 5 : -1;
        Map<Integer, Long> solveAt = new HashMap<>();
        Map<Hunt.Meeting, Long> started = new HashMap<>();
        long end = plan.minutes() * 60_000L;
        boolean[] online = new boolean[n];
        // measured from outside: how long a player at the keyboard stood with neither a partner nor a task
        long[] streak = new long[n];
        Map<Integer, Long> poolStart = new HashMap<>();
        List<String> poolLog = new ArrayList<>();
        Map<Integer, String> searching = new HashMap<>();
        Map<Integer, Long> searchUntil = new HashMap<>();
        long beyond = 0, inHunt = 0;
        List<String> worst = new ArrayList<>();
        long worstMax = 0;
        Map<String, Integer> standing = new java.util.TreeMap<>();
        for (long t = -60_000; t <= end; t += 1000) {
            for (int i = 0; i < n; i++) {
                String id = "p" + i;
                if (!online[i] && joinAt.get(i) <= t && !(i == gone && t >= 40 * 60_000) && !(i == back && t >= 30 * 60_000 && t < 37 * 60_000)) {
                    online[i] = true;
                    if (t > 0) pos[i] = HuntTest.at(rnd.nextGaussian() * 6, rnd.nextGaussian() * 6);
                    h.join(id, "P" + i, pos[i], t);
                }
                if (online[i] && ((i == gone && t >= 40 * 60_000) || (i == back && t >= 30 * 60_000 && t < 37 * 60_000))) {
                    online[i] = false;
                    h.leave(id, t);
                }
            }
            if (t == 0) h.start(0);
            for (int i = 0; i < n; i++) {
                if (!online[i]) continue;
                Runner r = h.runner("p" + i);
                boolean active = !(i == afk && t >= 50 * 60_000 && t < 55 * 60_000);
                Pos target = h.target(r);
                // a snippet is hidden: it takes a minute or two of looking before the player walks onto it
                if (r.solo() != null) {
                    if (!r.solo().id().equals(searching.get(i))) {
                        searching.put(i, r.solo().id());
                        searchUntil.put(i, t + 40_000 + rnd.nextInt(60_000));
                    }
                    if (t < searchUntil.get(i)) target = null;
                }
                if (target != null && active) {
                    double dx = target.x() - pos[i].x(), dz = target.z() - pos[i].z();
                    double d = Math.sqrt(dx * dx + dz * dz);
                    double step = speed[i];
                    if (d <= step + 1) pos[i] = HuntTest.at(target.x() + 0.5, target.z());
                    else pos[i] = HuntTest.at(pos[i].x() + dx / d * step, pos[i].z() + dz / d * step);
                }
                h.move("p" + i, pos[i], active, t);
            }
            h.tick(t);
            for (int i = 0; i < n; i++) {
                Runner r = h.runner("p" + i);
                if (r != null) {
                    State st = h.state(r);
                    boolean inPool = st == State.FREE || st == State.SOLO;
                    if (inPool && !poolStart.containsKey(i)) poolStart.put(i, t);
                    if (!inPool && poolStart.containsKey(i)) {
                        long d = t - poolStart.remove(i);
                        if (d > 240_000) {
                            poolLog.add(String.format(Locale.ROOT, "P%d %ds until min %.1f -> %s", i, d / 1000, t / 60_000.0, st));
                        }
                    }
                }
                if (online[i] && h.phase() == Hunt.Phase.SPREAD) inHunt += 1000;
                boolean idle = online[i] && r != null && h.state(r) == State.FREE && h.phase() == Hunt.Phase.SPREAD && !(i == afk && t >= 50 * 60_000 && t < 56 * 60_000);
                if (idle) {
                    streak[i] += 1000;
                    standing.merge((streak[i] > 20_000 ? "past 20 s, " : "first 20 s, ") + reason(h, r), 1, Integer::sum);
                    if (streak[i] > 20_000) beyond += 1000;
                    continue;
                }
                if (streak[i] >= 30_000) {
                    worst.add(String.format(Locale.ROOT, "P%d %ds at min %.1f", i, streak[i] / 1000, t / 60_000.0));
                }
                worstMax = Math.max(worstMax, streak[i]);
                streak[i] = 0;
            }
            // the pairs that are together think, and one of them answers when they have it
            for (Hunt.Place p : h.places()) {
                Hunt.Meeting m = p.meeting();
                if (m == null || !m.together()) continue;
                if (!started.containsKey(m)) {
                    started.put(m, t);
                    double s = 1;
                    for (Runner x : m.members()) s *= skill[Integer.parseInt(x.id.substring(1))];
                    // a median of three and a half minutes, some far longer
                    long think = (long) (210_000 * Math.exp(rnd.nextGaussian() * 0.5) / s);
                    solveAt.put(m.number, t + think);
                }
                long at = solveAt.get(m.number);
                if (m.hintReady() && !m.hintTaken()) {
                    h.hint(m.members().get(0).id);
                    solveAt.put(m.number, t + Math.max(10_000, (at - t) / 3));
                }
                if (t >= at) {
                    String who = m.members().get(rnd.nextInt(m.members().size())).id;
                    if (rnd.nextInt(10) == 0) h.answer(who, "falsch", t);
                    h.answer(who, "Schnee", t);
                }
            }
            h.drain();
            if (h.phase() == Hunt.Phase.DONE) {
                end = t;
                break;
            }
        }
        List<Integer> partners = new ArrayList<>(), meetings = new ArrayList<>();
        long poolSum = 0, poolMax = 0, emptySum = 0, emptyMax = 0;
        int pools = 0, repeats = 0, trios = 0, solos = 0, helped = 0, revisits = 0;
        StringBuilder text = new StringBuilder();
        for (Runner r : h.runners()) {
            partners.add(r.contacts());
            meetings.add(r.solved() + r.helped());
            for (long p : r.pools()) {
                poolSum += p;
                poolMax = Math.max(poolMax, p);
                pools++;
            }
            for (long e : r.empties()) {
                emptySum += e;
                emptyMax = Math.max(emptyMax, e);
            }
            for (String o : r.met()) if (r.timesMet(o) > 1) repeats++;
            trios += r.trios();
            solos += r.solos();
            helped += r.helped();
            if (r.solved() + r.helped() > r.visited().size()) revisits += r.solved() + r.helped() - r.visited().size();
        }
        repeats /= 2;
        for (long x : streak) worstMax = Math.max(worstMax, x);
        long fw = worstMax;
        Result res = new Result(plan, partners, meetings, pools == 0 ? 0 : poolSum / 1000.0 / pools, poolMax / 1000.0, pools == 0 ? 0 : emptySum / 1000.0 / pools,
                fw / 1000.0, repeats, trios, solos, helped, revisits, h.phase() == Hunt.Phase.DONE ? end : -1, h.meetingsSoFar(), "");
        text.append(String.format(Locale.ROOT, "%d players (%d late, 1 leaves, 1 leaves and comes back, 1 away 5 min), %d stations, %d min:%n",
                n, plan.late(), plan.stations(), plan.minutes()));
        text.append(String.format(Locale.ROOT, "  different partners per player: mean %.1f, min %d, max %d   %s%n", partners.stream().mapToInt(x -> x).average().orElse(0),
                partners.stream().mapToInt(x -> x).min().orElse(0), partners.stream().mapToInt(x -> x).max().orElse(0), histogram(partners)));
        text.append(String.format(Locale.ROOT, "  stations per player: mean %.1f, min %d, max %d; meetings %d, trios joined %d, solved with the solution %d%n",
                meetings.stream().mapToInt(x -> x).average().orElse(0), meetings.stream().mapToInt(x -> x).min().orElse(0), meetings.stream().mapToInt(x -> x).max().orElse(0),
                h.meetingsSoFar(), trios, helped));
        text.append(String.format(Locale.ROOT, "  between two stations (free until sent on): mean %.0f s, max %.0f s; of it with nothing to do: mean %.0f s, max %.0f s; little tasks %d%n",
                res.poolMean(), res.poolMax(), res.emptyMean(), res.emptyMax(), solos));
        text.append(String.format(Locale.ROOT, "  standing with nothing to do, longest: %d s; spells of 30 s or more: %d %s%n", fw / 1000, worst.size(),
                worst.size() > 6 ? worst.subList(0, 6) + " ..." : worst));
        text.append("  longer than 4 min between two stations: ").append(poolLog).append(" (P5 is away 5 min, P4 leaves and comes back)").append(String.format("%n"));
        text.append(String.format(Locale.ROOT, "  standing past the 20 s before a task: %.1f%% of the time players were in the hunt%n", 100.0 * beyond / Math.max(1, inHunt)));
        text.append("  seconds standing, by reason: ").append(standing).append(String.format("%n"));
        text.append(String.format(Locale.ROOT, "  pairs that met twice: %d; a station seen twice: %d; treasure opened at %s%n", repeats, revisits,
                res.openedAt() < 0 ? "not within the time" : String.format(Locale.ROOT, "%.1f min", res.openedAt() / 60_000.0)));
        return new Result(plan, partners, meetings, res.poolMean(), res.poolMax(), res.emptyMean(), fw / 1000.0, repeats, trios, solos, helped, revisits, res.openedAt(),
                h.meetingsSoFar(), text.toString());
    }

    /** Why a player stands about this second: nobody else free, only people met before, no station left for them, or no spot for a task. */
    private static String reason(Hunt h, Runner r) {
        int others = 0, unmet = 0;
        for (Runner q : h.runners()) {
            if (q == r || !q.online() || q.meeting() != null || q.finale() || !(h.state(q) == State.FREE || h.state(q) == State.SOLO)) continue;
            others++;
            if (r.timesMet(q.id) == 0) unmet++;
        }
        int stations = 0;
        for (Hunt.Place p : h.places()) if (p.meeting() == null && !r.visited().contains(p.def.id())) stations++;
        if (others == 0) return stations == 0 ? "alone, no station" : "alone";
        if (unmet == 0) return "only met ones free";
        return stations == 0 ? "no station free" : "partner free, no common station";
    }

    private static String histogram(List<Integer> xs) {
        Map<Integer, Integer> c = new java.util.TreeMap<>();
        for (int x : xs) c.merge(x, 1, Integer::sum);
        StringBuilder b = new StringBuilder("(");
        c.forEach((k, v) -> b.append(b.length() > 1 ? ", " : "").append(v).append("x").append(k));
        return b.append(")").toString();
    }

    private HuntSimulation() {
    }
}
