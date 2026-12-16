package de.kronwerke.core.season;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

import java.time.ZoneId;

import org.junit.jupiter.api.Test;

/** The time a closed door names, in both languages. */
class StartGateWhenTest {
    @Test
    void minutesAreNamedWhereThereAreSome() {
        ZoneId berlin = ZoneId.of("Europe/Berlin");
        assertArrayEquals(new String[] {"am Freitag, 18. Dezember 2026, um 19:30 Uhr", "on Friday, 18 December 2026, at 7:30 pm CET"}, StartGate.when("2026-12-18T19:30", () -> berlin));
        assertArrayEquals(new String[] {"am Samstag, 16. Januar 2027, um 18 Uhr", "on Saturday, 16 January 2027, at 6 pm CET"}, StartGate.when("2027-01-16T18:00", () -> berlin));
        assertArrayEquals(new String[] {"bald", "soon"}, StartGate.when("", () -> berlin));
    }
}
