package de.kronwerke.core.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.EventData.Pos;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Hunt.Kind;
import de.kronwerke.core.event.logic.Hunt.Note;
import de.kronwerke.core.event.logic.Hunt.Runner;
import de.kronwerke.core.event.logic.Hunt.State;
import org.junit.jupiter.api.Test;

/** The rules of the hunt that need no game: who is paired with whom, where they go, and what happens when somebody does not come. */
class HuntTest {
    static final String DIM = "minecraft:overworld";

    static Pos at(double x, double z) {
        return new Pos(DIM, x, 64, z);
    }

    static EventData.Station station(String id, double x, double z) {
        JsonArray pieces = new JsonArray();
        pieces.add("Teil A");
        pieces.add("Teil B");
        return new EventData.Station(id, new JsonPrimitive(id), at(x, z), -1, List.of(new JsonPrimitive("Hin zu " + id)),
                List.of(new EventData.Riddle(List.of(new EventData.Piece(new JsonPrimitive("A"), "", 0), new EventData.Piece(new JsonPrimitive("B"), "", 0)),
                        List.of("Schnee"), new JsonPrimitive("Tipp"), new JsonPrimitive("Schnee"))));
    }

    static EventData data(List<EventData.Station> stations, List<EventData.Spot> spots) {
        EventData.Treasure t = new EventData.Treasure(at(0, 0), 8, List.of(new JsonPrimitive("Zum Schatz")), List.of(), null, List.of(), "");
        return new EventData(EventData.Rules.DEFAULT, stations, spots, t, List.of());
    }

    static List<EventData.Station> ring(int n, double r) {
        List<EventData.Station> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(station("s" + i, Math.cos(i * 2 * Math.PI / n) * r, Math.sin(i * 2 * Math.PI / n) * r));
        return out;
    }

    static List<Kind> kinds(List<Note> notes, String player) {
        return notes.stream().filter(n -> n.player().equals(player)).map(Note::kind).collect(Collectors.toList());
    }

    /** Walks a player onto their target. */
    static void arrive(Hunt h, String id, long now) {
        Runner r = h.runner(id);
        Pos t = h.target(r);
        h.move(id, t, true, now);
    }

    @Test
    void twoPlayersMeetSolveAndGetNewTrails() {
        Hunt h = new Hunt(data(ring(4, 100), List.of()), 1);
        h.join("a", "Anna", at(0, 0), 0);
        h.join("b", "Ben", at(5, 0), 0);
        h.start(1000);
        h.tick(1000);
        List<Note> n = h.drain();
        assertEquals(List.of(Kind.PAIRED), kinds(n, "a"));
        assertEquals(List.of(Kind.PAIRED), kinds(n, "b"));
        Runner a = h.runner("a"), b = h.runner("b");
        assertNotNull(a.meeting());
        assertEquals(a.meeting(), b.meeting());
        assertEquals(State.TRAVEL, h.state(a));
        assertNotEquals(a.meeting().role("a"), a.meeting().role("b"), "each holds a different piece");
        assertEquals(Hunt.Answer.NOT_TOGETHER, h.answer("a", "schnee", 2000));
        arrive(h, "a", 30_000);
        h.tick(30_000);
        assertEquals(List.of(Kind.ARRIVED), kinds(h.drain(), "a"));
        assertEquals(State.WAIT, h.state(a));
        arrive(h, "b", 40_000);
        h.tick(40_000);
        assertEquals(List.of(Kind.TOGETHER), kinds(h.drain(), "b"));
        assertEquals(1, a.contacts());
        assertEquals(Hunt.Answer.WRONG, h.answer("b", "Eis", 50_000));
        assertEquals(Hunt.Answer.RIGHT, h.answer("b", "  SCHNEE!", 60_000));
        List<Note> solved = h.drain();
        assertTrue(kinds(solved, "a").contains(Kind.SOLVED));
        assertNull(a.meeting());
        assertEquals(State.FREE, h.state(a));
        // the two have met: nobody else is there, so they are not sent to each other again at once
        h.tick(61_000);
        assertNull(a.meeting());
        assertEquals(1, a.visited().size());
    }

    @Test
    void answersAreComparedLoosely() {
        assertEquals("schluessel", EventData.normalize("Schlüssel."));
        assertEquals("gruss", EventData.normalize("Gruß"));
        assertEquals("", EventData.normalize("  --  "));
    }

    @Test
    void nobodyIsPairedTwiceWhileOthersAreFree() {
        Hunt h = new Hunt(data(ring(8, 100), List.of()), 2);
        for (int i = 0; i < 4; i++) h.join("p" + i, "P" + i, at(i, 0), 0);
        h.start(0);
        h.tick(0);
        h.drain();
        // both pairs meet and solve at the same moment
        for (int i = 0; i < 4; i++) arrive(h, "p" + i, 20_000);
        h.tick(20_000);
        for (int i = 0; i < 4; i += 1) if (h.runner("p" + i).meeting() != null) h.answer("p" + i, "Schnee", 30_000);
        h.tick(31_000);
        for (int i = 0; i < 4; i++) {
            Runner r = h.runner("p" + i);
            assertNotNull(r.meeting(), "everybody has a new partner at once");
            for (Runner other : h.partners(r)) assertEquals(0, r.timesMet(other.id), "a new partner, not the one before");
        }
    }

    @Test
    void theOddOneJoinsAPairOnItsWay() {
        Hunt h = new Hunt(data(ring(4, 100), List.of()), 3);
        h.join("a", "A", at(0, 0), 0);
        h.join("b", "B", at(1, 0), 0);
        h.join("c", "C", at(2, 0), 0);
        h.start(0);
        h.tick(0);
        assertNull(h.runner("c").meeting(), "the third waits a moment for somebody to become free");
        h.tick(5_000);
        assertNull(h.runner("c").meeting());
        h.tick(20_000);
        List<Note> n = h.drain();
        assertTrue(kinds(n, "c").contains(Kind.TRIO));
        assertTrue(kinds(n, "a").contains(Kind.TRIO_JOINED));
        Hunt.Meeting m = h.runner("c").meeting();
        assertEquals(3, m.members().size());
        assertEquals(3, m.members().stream().map(r -> m.role(r.id)).distinct().count(), "three roles");
        for (String id : List.of("a", "b", "c")) arrive(h, id, 40_000);
        h.tick(40_000);
        assertEquals(2, h.runner("c").contacts());
    }

    @Test
    void whoFindsNobodyGetsALittleTaskNearbyAndIsPairedWhenSomebodyIsFree() {
        List<EventData.Spot> spots = List.of(new EventData.Spot("x", at(520, 20), new JsonPrimitive("Schnipsel")));
        Hunt h = new Hunt(data(ring(4, 100), spots), 4);
        h.join("a", "A", at(0, 0), 0);
        h.join("b", "B", at(1, 0), 0);
        h.start(0);
        h.tick(0);
        // c comes late from far away: too far to join the pair
        h.join("c", "C", at(500, 0), 1000);
        h.tick(10_000);
        assertEquals(State.FREE, h.state(h.runner("c")));
        h.tick(21_000);
        assertTrue(kinds(h.drain(), "c").contains(Kind.SOLO));
        assertEquals(State.SOLO, h.state(h.runner("c")));
        assertEquals("x", h.runner("c").solo().id());
        h.move("c", at(520, 21), true, 50_000);
        h.tick(50_000);
        assertTrue(kinds(h.drain(), "c").contains(Kind.SOLO_DONE));
        // the pair solves: c is paired with one of them straight away
        arrive(h, "a", 60_000);
        arrive(h, "b", 60_000);
        h.tick(60_000);
        h.answer("a", "schnee", 70_000);
        h.tick(70_000);
        assertNotNull(h.runner("c").meeting());
        assertEquals(1, h.partners(h.runner("c")).size());
        // c had nothing to do only for the 20 seconds before the task and until the next tick gave another (a spot made up near c)
        assertEquals(30_000, h.runner("c").empties().get(0));
    }

    @Test
    void aPartnerWhoDoesNotComeIsLetGoAndTheOneWaitingGetsAnother() {
        Hunt h = new Hunt(data(ring(6, 100), List.of()), 5);
        h.join("a", "A", at(0, 0), 0);
        h.join("b", "B", at(1, 0), 0);
        h.start(0);
        h.tick(0);
        h.drain();
        arrive(h, "a", 30_000);
        h.tick(30_000);
        // b stands still; the walk would have taken about 25 seconds, so b is let go 90 seconds after a came
        h.tick(100_000);
        assertNotNull(h.runner("b").meeting(), "too early: " + h.drain());
        h.tick(121_000);
        List<Note> n = h.drain();
        assertTrue(kinds(n, "b").contains(Kind.TOO_LATE));
        assertTrue(kinds(n, "a").contains(Kind.PARTNER_LOST));
        assertNull(h.runner("b").meeting());
        assertNotNull(h.runner("a").meeting(), "a keeps the station and waits there");
        // a newcomer is sent to a, at a's station
        h.join("c", "C", at(50, 0), 122_000);
        h.tick(122_000);
        n = h.drain();
        assertTrue(kinds(n, "a").contains(Kind.PARTNER_NEW));
        assertEquals(h.runner("a").meeting(), h.runner("c").meeting());
        assertEquals(0, h.runner("a").contacts());
    }

    @Test
    void theOneWaitingAloneGoesBackToThePoolFirstInLine() {
        Hunt h = new Hunt(data(ring(6, 100), List.of()), 6);
        h.join("a", "A", at(0, 0), 0);
        h.join("b", "B", at(1, 0), 0);
        h.start(0);
        h.tick(0);
        arrive(h, "a", 30_000);
        h.tick(30_000);
        h.leave("b", 40_000);
        h.tick(41_000);
        assertNotNull(h.runner("a").meeting());
        h.tick(61_000);
        assertNull(h.runner("a").meeting(), "nobody came in the time: back to the pool");
        // first in line, and since a waited already, a little task at once
        assertEquals(State.SOLO, h.state(h.runner("a")));
    }

    @Test
    void leaversLeaveCleanlyAndComeBackWithWhatTheyDid() {
        Hunt h = new Hunt(data(ring(4, 100), List.of()), 7);
        h.join("a", "A", at(0, 0), 0);
        h.join("b", "B", at(1, 0), 0);
        h.start(0);
        h.tick(0);
        arrive(h, "a", 10_000);
        arrive(h, "b", 10_000);
        h.tick(10_000);
        h.answer("a", "schnee", 20_000);
        h.leave("b", 25_000);
        assertEquals(State.OFFLINE, h.state(h.runner("b")));
        h.join("b", "B", at(0, 0), 60_000);
        assertEquals(1, h.runner("b").contacts());
        assertEquals(1, h.runner("b").visited().size());
        assertEquals(State.FREE, h.state(h.runner("b")));
    }

    @Test
    void neverPairsAreKeptApart() {
        Hunt h = new Hunt(data(ring(4, 100), List.of()), 8);
        h.never("Anna", "Ben", true);
        h.join("a", "Anna", at(0, 0), 0);
        h.join("b", "Ben", at(1, 0), 0);
        h.start(0);
        for (long t = 0; t <= 600_000; t += 1000) h.tick(t);
        assertNull(h.runner("a").meeting());
        h.join("c", "Cleo", at(2, 0), 601_000);
        h.tick(601_000);
        assertNotNull(h.runner("c").meeting());
        assertNotNull(h.runner("a").meeting(), "Anna, free longest, gets Cleo");
    }

    @Test
    void hintAfterFourMinutesSolutionAfterEight() {
        Hunt h = new Hunt(data(ring(4, 100), List.of()), 9);
        h.join("a", "A", at(0, 0), 0);
        h.join("b", "B", at(1, 0), 0);
        h.start(0);
        h.tick(0);
        arrive(h, "a", 10_000);
        arrive(h, "b", 10_000);
        h.tick(10_000);
        h.drain();
        assertFalse(h.hint("a"));
        h.tick(250_000);
        assertTrue(kinds(h.drain(), "a").contains(Kind.HINT_READY));
        assertTrue(h.hint("b"));
        assertTrue(kinds(h.drain(), "a").contains(Kind.HINT), "the hint is shown to both");
        h.tick(490_000);
        assertTrue(kinds(h.drain(), "a").contains(Kind.SOLUTION));
        assertEquals(1, h.runner("a").helped());
        assertEquals(1, h.runner("a").visited().size());
    }

    @Test
    void theTreasureOpensWhenEverybodyHasBroughtTheirPiece() {
        Hunt h = new Hunt(data(ring(4, 100), List.of()), 10);
        h.join("a", "A", at(50, 0), 0);
        h.join("b", "B", at(51, 0), 0);
        h.join("c", "C", at(52, 0), 0);
        h.start(0);
        h.tick(0);
        h.finale(5_000);
        h.tick(5_000);
        for (String id : List.of("a", "b", "c")) assertEquals(State.FINALE, h.state(h.runner(id)));
        assertEquals(3, h.runners().stream().map(Runner::piece).distinct().count(), "a piece each");
        h.move("a", at(1, 1), true, 10_000);
        h.move("b", at(2, 1), true, 10_000);
        h.tick(10_000);
        assertEquals(Hunt.Phase.FINALE, h.phase());
        // c is away from the keyboard: does not hold the others up
        h.move("c", at(52, 0), false, 11_000);
        h.tick(11_000);
        assertEquals(Hunt.Phase.DONE, h.phase());
    }

    @Test
    void whatWasDoneSurvivesARestart() {
        Hunt h = new Hunt(data(ring(4, 100), List.of()), 11);
        h.join("a", "A", at(0, 0), 0);
        h.join("b", "B", at(1, 0), 0);
        h.start(0);
        h.tick(0);
        arrive(h, "a", 10_000);
        arrive(h, "b", 10_000);
        h.tick(10_000);
        h.answer("a", "schnee", 20_000);
        h.never("A", "C", true);
        JsonObject saved = JsonParser.parseString(h.save(30_000).toString()).getAsJsonObject();
        Hunt again = new Hunt(data(ring(4, 100), List.of()), 12);
        again.restore(saved);
        assertEquals(Hunt.Phase.SPREAD, again.phase());
        assertEquals(State.OFFLINE, again.state(again.runner("a")));
        again.join("a", "A", at(0, 0), 31_000);
        assertEquals(1, again.runner("a").contacts());
        assertEquals(1, again.runner("a").visited().size());
        assertTrue(again.neverPairs().contains("a|c"));
    }

    @Test
    void aReadmeExampleReads() throws Exception {
        java.nio.file.Path root = java.nio.file.Path.of("event");
        if (!java.nio.file.Files.isDirectory(root)) return;
        EventData d = EventData.read(root);
        assertTrue(d.problems().isEmpty(), "problems: " + d.problems());
        assertTrue(d.stations().size() >= 2);
        for (EventData.Station s : d.stations()) {
            assertTrue(s.riddles().size() >= 2, s.id() + " has variants");
            for (EventData.Riddle r : s.riddles()) {
                assertTrue(r.pieces().size() >= 2);
                assertTrue(r.accepts(r.answers().get(0)));
            }
        }
        assertNotNull(d.treasure().pos());
    }
}
