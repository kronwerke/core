package de.kronwerke.core.event;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Whole evenings with trains: twenty players for ninety minutes (the evening of 18.12.2026),
 * four to six (the test run of 16.12.2026), thirty, and an odd number. The figures are
 * printed for whoever plans the evening; the assertions hold what the hunt promises.
 */
class HuntSimulationTest {
    private static HuntSimulation.Result check(HuntSimulation.Plan plan) {
        HuntSimulation.Result r = HuntSimulation.run(plan);
        System.out.print(r.text());
        // everybody met people, and hardly anybody met the same person twice
        assertTrue(r.partners().stream().mapToInt(x -> x).min().orElse(0) >= Math.min(3, plan.players() - 1), r.text());
        // (with five or six everybody has met everybody after half an hour: repeats are what is left)
        if (plan.players() >= 10) assertTrue(r.repeats() * 10 <= r.meetingsTotal(), r.text());
        // a ride is at least the half minute and nobody is kept in a train for ages
        assertTrue(r.rides().stream().allMatch(x -> x >= 29_000), r.text());
        assertTrue(HuntSimulation.pct(r.rides(), 90) <= (plan.players() >= 10 ? 240_000 : 360_000), r.text());
        // whoever gets out at a station does not stand there alone for long
        assertTrue(HuntSimulation.pct(r.waits(), 90) <= 30_000, r.text());
        assertTrue(r.openedAt() > 0, "the treasure opened: " + r.text());
        return r;
    }

    @Test
    void twentyPlayersTheEvening() {
        check(new HuntSimulation.Plan(20, 2, 12, 10, 95, 1812));
    }

    @Test
    void twentyPlayersSixteenStations() {
        check(new HuntSimulation.Plan(20, 2, 16, 10, 95, 1812));
    }

    @Test
    void theTestRunWithFiveAndSix() {
        // a small group has met everybody after half an hour: the test run lets repeats come sooner
        String small = "{\"repeat_after\": 60, \"finale_at\": 50}";
        check(new HuntSimulation.Plan(6, 0, 6, 3, 60, 1612, small));
        check(new HuntSimulation.Plan(5, 0, 6, 3, 60, 1613, small));
        check(new HuntSimulation.Plan(4, 0, 4, 2, 60, 1614, "{\"finale_at\": 50}"));
    }

    @Test
    void thirtyPlayers() {
        check(new HuntSimulation.Plan(30, 3, 16, 15, 95, 1218));
    }

    @Test
    void severalEveningsAgree() {
        for (long seed = 1; seed <= 5; seed++) check(new HuntSimulation.Plan(20, 2, 12, 10, 95, seed * 31));
    }
}
