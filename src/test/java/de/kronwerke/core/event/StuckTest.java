package de.kronwerke.core.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Hunt.Kind;
import de.kronwerke.core.event.logic.Hunt.Runner;
import de.kronwerke.core.event.logic.Puzzle;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/** Nobody stays stuck at a station: every riddle can be won, and who cannot win it can go on. */
class StuckTest {
    private static EventData read(Map<String, String> pack) throws Exception {
        Path root = Files.createTempDirectory("event");
        Files.writeString(root.resolve("event.json"), "{}");
        return EventData.read(root, pack);
    }

    private static final String BOARD = """
            {"name": "Board", "pos": [0, 64, 0], "riddles": [{"type": "answer", "answers": ["{answer}"], "pieces": ["a {zeit}", "b"],
             "solution": {"de": "Tippt {answer}.", "en": "Type {answer}."},
             "variants": [{"texts": {"zeit": "19:15", "answer": "1952"}}, {"texts": {"zeit": "19:15", "answer": %s}}]}]}
            """;

    /** The departure board kept its answer among the texts, where no answer was looked for: 1952 was never right. */
    @Test
    void anAnswerAmongTheTextsCounts() throws Exception {
        EventData d = read(Map.of("stations/06.json", BOARD.formatted("{\"de\": \"Keks\", \"en\": \"cookie\"}")));
        EventData.Station s = d.station("06");
        EventData.Riddle r = s.riddles().get(0);
        Puzzle time = new Puzzle(s, r, 2, new Random(1), r.variants().get(0));
        assertTrue(time.answer("19:52"));
        assertTrue(time.answer("1952"));
        assertFalse(time.answer("answer"));
        Puzzle word = new Puzzle(s, r, 2, new Random(1), r.variants().get(1));
        assertTrue(word.answer("Keks"));
        assertTrue(word.answer("cookie"));
        assertTrue(d.problems().stream().noneMatch(p -> p.startsWith("station 06, variant")), d.problems().toString());
    }

    /** A riddle nobody can win is named when the files are read. */
    @Test
    void aRiddleNobodyCanWinIsNamed() throws Exception {
        EventData d = read(Map.of(
                "stations/06.json", BOARD.replace("[\"{answer}\"]", "[\"{anwser}\"]").formatted("\"x\""),
                "stations/07.json", "{\"pos\": [500, 64, 0], \"riddles\": [{\"type\": \"all\", \"pieces\": [\"a\", \"b {nobody}\"], \"conditions\": [{\"block\": [0, 1, 0], \"is\": \"{what}\"}]}]}"));
        assertTrue(d.problems().stream().anyMatch(p -> p.contains("06") && p.contains("no answer is ever right")), d.problems().toString());
        assertTrue(d.problems().stream().anyMatch(p -> p.contains("07") && p.contains("a condition has a word nobody fills in")), d.problems().toString());
        assertTrue(d.problems().stream().anyMatch(p -> p.contains("07") && p.contains("{nobody}")), d.problems().toString());
    }

    private static Hunt together(int players) {
        Hunt h = new Hunt(HuntTest.data(HuntTest.ring(8, 600), 8), 7);
        for (int i = 0; i < players; i++) h.join("p" + i, "P" + i, HuntTest.lobby(), 0);
        h.start(0);
        return h;
    }

    private static long untilTogether(Hunt h) {
        for (long t = 0; t < 600_000; t += 1000) {
            for (Runner r : h.runners()) h.move(r.id, HuntTest.lobby(), true, t);
            HuntTest.boardAll(h);
            h.tick(t);
            for (Hunt.Place p : h.places()) if (p.meeting() != null && p.meeting().together()) return t;
        }
        throw new AssertionError("nobody met");
    }

    @Test
    void aGroupThatIsStuckGoesOnWhenEverybodyWantsTo() {
        Hunt h = together(2);
        long t = untilTogether(h);
        assertEquals(Hunt.Skip.TOO_EARLY, h.skip("p0", t + 1000));
        long later = t + h.rules().skipAfter() * 1000L;
        h.drain();
        h.tick(later);
        assertTrue(HuntTest.kinds(h.drain(), "p0").contains(Kind.SKIP_READY));
        assertEquals(Hunt.Skip.WAITING, h.skip("p0", later));
        assertTrue(HuntTest.kinds(h.drain(), "p1").contains(Kind.SKIP_WISH));
        assertEquals(Hunt.Skip.WAITING, h.skip("p0", later + 1000));
        assertEquals(Hunt.Skip.DONE, h.skip("p1", later + 2000));
        assertTrue(HuntTest.kinds(h.drain(), "p0").contains(Kind.SKIPPED));
        assertNull(h.runner("p0").meeting());
        assertEquals(1, h.runner("p0").helped());
        // and the train comes as after every solved riddle
        h.tick(later + 3000);
        assertEquals(Hunt.State.BOARD, h.state(h.runner("p0")));
    }

    @Test
    void aPartnerAwayFromTheKeyboardDoesNotHoldTheOther() {
        Hunt h = together(2);
        long later = untilTogether(h) + h.rules().skipAfter() * 1000L;
        h.move("p1", HuntTest.lobby(), false, later);
        assertEquals(Hunt.Skip.DONE, h.skip("p0", later));
    }

    @Test
    void anAdminEndsARiddle() {
        Hunt h = together(2);
        long t = untilTogether(h);
        String station = h.runner("p0").at().def.id();
        assertFalse(h.solveNow("nowhere", t));
        assertTrue(h.solveNow(station, t));
        assertEquals(1, h.runner("p1").solved());
    }

    /** Of three the first leaves: a riddle that wants an A and a B still has both. */
    @Test
    void theThirdTakesThePieceOfWhoLeft() {
        for (String gone : List.of("A", "B")) {
            Hunt h = together(3);
            long t = untilTogether(h);
            Hunt.Meeting m = h.runner("p0").meeting();
            assertEquals(3, m.members().size());
            int role = gone.equals("A") ? 0 : 1;
            Runner leaver = m.members().stream().filter(r -> m.role(r.id) == role).findFirst().orElseThrow();
            h.leave(leaver.id, t + 1000);
            assertEquals(List.of(0, 1), m.members().stream().map(r -> m.role(r.id)).sorted().toList(), "without " + gone);
        }
    }

    @Test
    void twoAreSentToAStationOfOnesChoice() {
        Hunt h = together(2);
        assertEquals("no station mars", h.force("P0", "P1", "mars", 0));
        assertNull(h.force("P0", "P1", "s5", 0));
        assertEquals("s5", h.runner("p0").meeting().place().def.id());
    }

    /** The pack's own stations, when the pack lies beside this repository (or -DkwPack names it): every variant can be won, no text is too long. */
    @Test
    void everyVariantOfThePacksStationsCanBeWon() throws Exception {
        Path dir = Path.of(System.getProperty("kwPack", "../pack"), "kubejs/data/kwevent/kronwerke_event/stations");
        Assumptions.assumeTrue(Files.isDirectory(dir));
        Map<String, String> pack = new HashMap<>();
        try (var files = Files.list(dir)) {
            for (Path f : files.toList()) pack.put("stations/" + f.getFileName(), Files.readString(f));
        }
        EventData d = read(pack);
        assertEquals(16, d.stations().size());
        assertEquals(List.of(), d.problems().stream().filter(p -> p.startsWith("station")).toList());
        for (EventData.Station s : d.stations()) {
            for (EventData.Riddle r : s.riddles()) {
                for (EventData.Piece p : r.pieces()) {
                    int n = p.text().getAsJsonObject().get("de").getAsString().length();
                    assertTrue(n <= 480, "station " + s.id() + ": a piece has " + n + " letters, nobody reads that");
                }
            }
        }
    }
}
