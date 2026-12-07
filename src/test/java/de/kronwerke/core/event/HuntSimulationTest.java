package de.kronwerke.core.event;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Whole evenings with the planned numbers: thirty players for ninety minutes, with twelve
 * stations (the plan) and sixteen, and an odd number of players. The figures are printed for
 * whoever plans the evening; the assertions hold what the hunt promises.
 */
class HuntSimulationTest {
    private static HuntSimulation.Result check(HuntSimulation.Plan plan) {
        HuntSimulation.Result r = HuntSimulation.run(plan);
        System.out.print(r.text());
        // everybody met people, and nobody met the same person twice while somebody new was there
        assertTrue(r.partners().stream().mapToInt(x -> x).min().orElse(0) >= 3, r.text());
        assertTrue(r.repeats() * 10 <= r.meetingsTotal(), r.text());
        // nobody stands about with nothing to do past the wait for a partner, but for rare moments when no task is near
        assertTrue(r.emptyMax() <= 120, r.text());
        assertTrue(r.openedAt() > 0, "the treasure opened: " + r.text());
        return r;
    }

    @Test
    void thirtyPlayersTwelveStations() {
        check(new HuntSimulation.Plan(30, 3, 12, 95, 1218));
    }

    @Test
    void thirtyPlayersSixteenStations() {
        check(new HuntSimulation.Plan(30, 3, 16, 95, 1218));
    }

    @Test
    void anOddNumberOfPlayers() {
        check(new HuntSimulation.Plan(25, 2, 12, 95, 77));
    }

    @Test
    void severalEveningsAgree() {
        for (long seed = 1; seed <= 5; seed++) check(new HuntSimulation.Plan(30, 3, 12, 95, seed * 31));
    }
}
