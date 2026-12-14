package de.kronwerke.core.event;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Hunt.Runner;
import de.kronwerke.core.event.logic.Hunt.State;

/**
 * An evening played through in a second, with trains: players who take their time to step
 * into a train (some never do and are taken along), over a puzzle (now and then a wrong
 * answer, a hint, the solution), some come late, one leaves, one leaves and comes back, one
 * is away from the keyboard for a while. What comes out is how many different people each
 * met, how long the rides were and how long anybody waited for a partner.
 */
final class HuntSimulation {
    record Plan(int players, int late, int stations, int cars, int minutes, long seed, String rules) {
        Plan(int players, int late, int stations, int cars, int minutes, long seed) {
            this(players, late, stations, cars, minutes, seed, "{}");
        }
    }

    record Result(Plan plan, List<Integer> partners, List<Integer> meetings, int repeats, int trios, int helped, int revisits, long openedAt,
            int meetingsTotal, int ridesTotal, List<Long> rides, List<Long> waits, List<Long> pools, int carless, int busiestCars, String text) {
    }

    static Result run(Plan plan) {
        Random rnd = new Random(plan.seed());
        List<EventData.Station> stations = new ArrayList<>();
        for (int i = 0; i < plan.stations(); i++) {
            EventData.Station base = HuntTest.station("s" + i, 1000 + i * 400, 0);
            stations.add(new EventData.Station(base.id(), base.name(), base.pos(), List.of(base.riddles().get(0), base.riddles().get(0), base.riddles().get(0))));
        }
        Hunt h = new Hunt(HuntTest.data(stations, plan.cars(), EventData.Rules.parse(com.google.gson.JsonParser.parseString(plan.rules()).getAsJsonObject())), plan.seed());
        int n = plan.players();
        double[] skill = new double[n];
        for (int i = 0; i < n; i++) skill[i] = 0.7 + rnd.nextDouble() * 0.6;
        Map<Integer, Long> joinAt = new HashMap<>();
        for (int i = 0; i < n; i++) joinAt.put(i, i >= n - plan.late() ? (5 + (i - (n - plan.late())) * 9L) * 60_000 : -60_000L);
        int gone = n > 6 ? 3 : -1, back = n > 6 ? 4 : -1, afk = n > 6 ? 5 : -1;
        Map<Integer, Long> solveAt = new HashMap<>();
        Map<String, Long> stepIn = new HashMap<>();
        Map<String, Long> walkUp = new HashMap<>();
        long end = plan.minutes() * 60_000L;
        boolean[] online = new boolean[n];
        int carless = 0, busiest = 0;
        java.util.Set<Integer> seenRides = new java.util.HashSet<>();
        for (long t = -60_000; t <= end; t += 1000) {
            for (int i = 0; i < n; i++) {
                String id = "p" + i;
                boolean out = (i == gone && t >= 40 * 60_000) || (i == back && t >= 30 * 60_000 && t < 37 * 60_000);
                if (!online[i] && joinAt.get(i) <= t && !out) {
                    online[i] = true;
                    h.join(id, "P" + i, HuntTest.at(rnd.nextGaussian() * 4, 20 + rnd.nextGaussian() * 4), t);
                }
                if (online[i] && out) {
                    online[i] = false;
                    h.leave(id, t);
                }
            }
            if (t == 0) h.start(0);
            for (int i = 0; i < n; i++) {
                if (!online[i]) continue;
                Runner r = h.runner("p" + i);
                boolean active = !(i == afk && t >= 50 * 60_000 && t < 55 * 60_000);
                // a player steps into a waiting train after a while; one away from the keyboard never does
                if (r.ride() != null && r.ride().boarding()) {
                    String key = r.id + "#" + r.ride().number;
                    if (!stepIn.containsKey(key)) stepIn.put(key, t + (r.ride().from == null ? 5_000 + rnd.nextInt(40_000) : 3_000 + rnd.nextInt(25_000)));
                    h.inCar(r.id, active && t >= stepIn.get(key));
                }
                // in the finale, out of the train in the lobby and over to the treasure
                EventData.Pos p = HuntTest.at(5, 20);
                if (r.finale() && r.inLobby() && r.ride() == null) {
                    walkUp.putIfAbsent(r.id, t + 10_000 + rnd.nextInt(30_000));
                    if (t >= walkUp.get(r.id) && active) p = HuntTest.at(1, 1);
                }
                h.move("p" + i, p, active, t);
            }
            h.tick(t);
            int running = 0;
            for (Hunt.Ride ride : h.rides()) {
                if (ride.boarding()) continue;
                running++;
                if (ride.car() < 0 && seenRides.add(ride.number)) carless++;
            }
            busiest = Math.max(busiest, running);
            // the pairs that are together think, and one of them answers when they have it
            for (Hunt.Place p : h.places()) {
                Hunt.Meeting m = p.meeting();
                if (m == null || !m.together()) continue;
                if (!solveAt.containsKey(m.number)) {
                    double s = 1;
                    for (Runner x : m.members()) s *= skill[Integer.parseInt(x.id.substring(1))];
                    // a median of three and a half minutes, some far longer
                    solveAt.put(m.number, t + (long) (210_000 * Math.exp(rnd.nextGaussian() * 0.5) / s));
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
        List<Long> rides = new ArrayList<>(), waits = new ArrayList<>(), pools = new ArrayList<>();
        int repeats = 0, trios = 0, helped = 0, revisits = 0;
        for (Runner r : h.runners()) {
            partners.add(r.contacts());
            meetings.add(r.solved() + r.helped());
            rides.addAll(r.rides());
            waits.addAll(r.waits());
            pools.addAll(r.pools());
            for (String o : r.met()) if (r.timesMet(o) > 1) repeats++;
            trios += r.trios();
            helped += r.helped();
            if (r.solved() + r.helped() > r.visited().size()) revisits += r.solved() + r.helped() - r.visited().size();
        }
        repeats /= 2;
        String longest = "";
        long most = -1;
        for (Runner r : h.runners()) for (long x : r.pools()) if (x > most) {
            most = x;
            longest = r.name + " (" + r.contacts() + " met)";
        }
        long opened = h.phase() == Hunt.Phase.DONE ? end : -1;
        StringBuilder text = new StringBuilder();
        text.append(String.format(Locale.ROOT, "%d players (%d late, 1 leaves, 1 leaves and comes back, 1 away 5 min), %d stations, %d travel cars, %d min, rules %s:%n",
                n, plan.late(), plan.stations(), plan.cars(), plan.minutes(), plan.rules()));
        text.append(String.format(Locale.ROOT, "  different partners per player: mean %.1f, min %d, max %d   %s%n", mean(partners), min(partners), max(partners),
                histogram(partners)));
        text.append(String.format(Locale.ROOT, "  stations per player: mean %.1f, min %d, max %d; meetings %d, trios %d, solved with the solution %d%n", mean(meetings),
                min(meetings), max(meetings), h.meetingsSoFar(), trios, helped));
        text.append(String.format(Locale.ROOT, "  rides: %d, length mean %.0f s, median %.0f s, 90%% under %.0f s, longest %.0f s%n", rides.size(), meanL(rides) / 1000,
                pct(rides, 50) / 1000, pct(rides, 90) / 1000, pct(rides, 100) / 1000));
        text.append(String.format(Locale.ROOT, "  waiting in the car for the partner: mean %.1f s, 90%% under %.0f s, longest %.0f s%n", meanL(waits) / 1000,
                pct(waits, 90) / 1000, pct(waits, 100) / 1000));
        text.append(String.format(Locale.ROOT, "  without a partner (from solving until the next partner is named): mean %.0f s, 90%% under %.0f s, longest %.0f s (%s)%n",
                meanL(pools) / 1000, pct(pools, 90) / 1000, pct(pools, 100) / 1000, longest));
        text.append(String.format(Locale.ROOT, "  trains at once at most %d of %d cars; rides without a free car %d%n", busiest, plan.cars(), carless));
        text.append(String.format(Locale.ROOT, "  pairs that met twice: %d; a station seen twice: %d; treasure opened at %s%n", repeats, revisits,
                opened < 0 ? "not within the time" : String.format(Locale.ROOT, "%.1f min", opened / 60_000.0)));
        return new Result(plan, partners, meetings, repeats, trios, helped, revisits, opened, h.meetingsSoFar(), h.ridesSoFar(), rides, waits, pools, carless,
                busiest, text.toString());
    }

    static double mean(List<Integer> xs) {
        return xs.stream().mapToInt(x -> x).average().orElse(0);
    }

    static int min(List<Integer> xs) {
        return xs.stream().mapToInt(x -> x).min().orElse(0);
    }

    static int max(List<Integer> xs) {
        return xs.stream().mapToInt(x -> x).max().orElse(0);
    }

    static double meanL(List<Long> xs) {
        return xs.stream().mapToLong(x -> x).average().orElse(0);
    }

    static double pct(List<Long> xs, int p) {
        if (xs.isEmpty()) return 0;
        List<Long> s = new ArrayList<>(xs);
        s.sort(null);
        return s.get(Math.min(s.size() - 1, (int) Math.ceil(p / 100.0 * s.size()) - (p == 0 ? 0 : 1)));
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
