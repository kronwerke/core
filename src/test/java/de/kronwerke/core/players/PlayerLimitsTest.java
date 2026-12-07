package de.kronwerke.core.players;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlayerLimitsTest {

    @Test
    void theConfigWinsOverMaxPlayers() {
        assertEquals(100, PlayerLimits.admitted(100, 60));
        assertEquals(100, PlayerLimits.admitted(100, 200));
    }

    @Test
    void zeroKeepsMaxPlayers() {
        assertEquals(60, PlayerLimits.admitted(0, 60));
    }

    @Test
    void theShownNumberIsNotTheAdmittedOne() {
        assertEquals(60, PlayerLimits.shown(60, 100));
        assertEquals(60, PlayerLimits.shown(60, PlayerLimits.admitted(100, 40)));
    }

    @Test
    void zeroShowsWhatIsAdmitted() {
        assertEquals(100, PlayerLimits.shown(0, 100));
    }

    @Test
    void theQueueFollowsTheAdmittedNumberUnlessSetOtherwise() {
        assertEquals(100, PlayerLimits.queueLimit(0, 0, 100));
        assertEquals(80, PlayerLimits.queueLimit(0, 80, 100));
        assertEquals(70, PlayerLimits.queueLimit(70, 80, 100));
    }
}
