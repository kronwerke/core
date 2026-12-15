package de.kronwerke.core.event;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;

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
import de.kronwerke.core.event.logic.Puzzle;
import org.junit.jupiter.api.Test;

/** The rules of the hunt that need no game: who is paired with whom, who rides with whom, when the train arrives, what the puzzles accept. */
class HuntTest {
    static final String DIM = "kronwerke:event";

    /** Where the players stand in the lobby, away from the treasure. */
    static Pos lobby() {
        return at(0, 30);
    }

    static Pos at(double x, double z) {
        return new Pos(DIM, x, 64, z);
    }

    static EventData.Station station(String id, double x, double z) {
        return new EventData.Station(id, new JsonPrimitive(id), at(x, z),
                List.of(new EventData.Riddle(List.of(new EventData.Piece(new JsonPrimitive("A"), "", 0), new EventData.Piece(new JsonPrimitive("B"), "", 0)),
                        List.of("Schnee"), new JsonPrimitive("Tipp"), new JsonPrimitive("Schnee"))));
    }

    static EventData data(List<EventData.Station> stations, int cars) {
        return data(stations, cars, EventData.Rules.DEFAULT);
    }

    static EventData data(List<EventData.Station> stations, int cars, EventData.Rules rules) {
        EventData.Treasure t = new EventData.Treasure(at(0, 0), 8, List.of(), null, List.of(), "");
        List<EventData.Car> cs = new ArrayList<>();
        for (int i = 0; i < cars; i++) cs.add(new EventData.Car(at(5000 + i * 400, 0), 0));
        return new EventData(rules, stations, new EventData.Trains(List.of(new EventData.Car(at(0, 10), 0)), List.of(), cs), t, List.of());
    }

    static List<EventData.Station> ring(int n, double r) {
        List<EventData.Station> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(station("s" + i, Math.cos(i * 2 * Math.PI / n) * r, Math.sin(i * 2 * Math.PI / n) * r));
        return out;
    }

    static List<Kind> kinds(List<Note> notes, String player) {
        return notes.stream().filter(n -> n.player().equals(player)).map(Note::kind).collect(Collectors.toList());
    }

    /** Everybody whose train waits steps into it at once, as the server would tell it. */
    static void boardAll(Hunt h) {
        for (Runner r : h.runners()) if (r.ride() != null && r.ride().boarding()) h.inCar(r.id, true);
    }

    /** Ticks second by second up to the time, everybody boarding at once. */
    static List<Note> run(Hunt h, long from, long to) {
        List<Note> out = new ArrayList<>();
        for (long t = from; t <= to; t += 1000) {
            h.tick(t);
            boardAll(h);
            out.addAll(h.drain());
        }
        return out;
    }

    static Hunt two() {
        Hunt h = new Hunt(data(ring(4, 1000), 4), 1);
        h.join("a", "Anna", lobby(), 0);
        h.join("b", "Ben", lobby(), 0);
        return h;
    }

    @Test
    void thePairBoardsInTheLobbyRidesAndMeetsAtItsStation() {
        Hunt h = two();
        assertEquals(State.FREE, h.state(h.runner("a")));
        h.start(0);
        h.tick(0);
        List<Note> n = h.drain();
        assertEquals(List.of(Kind.PAIRED, Kind.BOARD), kinds(n, "a"));
        Runner a = h.runner("a"), b = h.runner("b");
        assertEquals(State.BOARD, h.state(a));
        assertEquals(a.ride(), b.ride());
        // one steps in, the train waits for the other
        h.inCar("a", true);
        h.tick(1000);
        assertTrue(a.ride().boarding());
        h.inCar("b", true);
        h.tick(2000);
        n = h.drain();
        assertEquals(List.of(Kind.DEPART), kinds(n, "a"));
        assertEquals("lobby|0", n.get(0).text());
        assertEquals(State.RIDE, h.state(a));
        // the shortest ride is half a minute
        n = run(h, 3000, 31_000);
        assertTrue(kinds(n, "a").isEmpty(), n.toString());
        n = run(h, 32_000, 32_000);
        assertEquals(List.of(Kind.ARRIVE, Kind.TOGETHER), kinds(n, "a"));
        assertEquals(List.of(Kind.ARRIVE, Kind.TOGETHER), kinds(n, "b"));
        assertEquals("0|" + a.meeting().place().def.id(), n.stream().filter(x -> x.kind() == Kind.ARRIVE).findFirst().get().text());
        assertEquals(State.TOGETHER, h.state(a));
        assertTrue(h.rides().isEmpty());
        assertEquals(Hunt.Answer.WRONG, h.answer("a", "Regen", 40_000));
        assertEquals(Hunt.Answer.COOLDOWN, h.answer("b", " SCHNEE! ", 41_000));
        assertEquals(Hunt.Answer.RIGHT, h.answer("b", " SCHNEE! ", 45_000));
        n = h.drain();
        assertTrue(kinds(n, "a").contains(Kind.SOLVED));
        assertEquals(1, a.contacts());
        // solved: the door opens again and the two board from the station
        n = run(h, 42_000, 42_000);
        assertTrue(kinds(n, "a").contains(Kind.BOARD), n.toString());
        assertEquals(State.BOARD, h.state(a));
        assertEquals(a.ride(), b.ride());
    }

    @Test
    void afterAStationThePairSplitsAndEachGetsOutWhereTheirNewPartnerDoes() {
        Hunt h = new Hunt(data(ring(6, 1000), 6), 3);
        for (String id : List.of("a", "b", "c", "d")) h.join(id, id.toUpperCase(), lobby(), 0);
        h.start(0);
        run(h, 0, 40_000);
        Runner a = h.runner("a");
        Runner first = h.partners(a).get(0);
        assertEquals(State.TOGETHER, h.state(a));
        // both stations solve, a little apart
        h.answer("a", "Schnee", 50_000);
        run(h, 50_000, 70_000);
        Runner other = h.runners().stream().filter(r -> r != a && r != first).findFirst().get();
        h.answer(other.id, "Schnee", 70_000);
        Map<String, Long> out = new java.util.HashMap<>();
        for (long t = 71_000; t <= 200_000; t += 1000) {
            h.tick(t);
            boardAll(h);
            for (Note x : h.drain()) if (x.kind() == Kind.ARRIVE) out.put(x.player(), t);
        }
        // everybody has a new partner they had not met
        for (Runner r : h.runners()) {
            assertEquals(2, r.contacts(), r.name);
            assertEquals(State.TOGETHER, h.state(r), r.name);
        }
        assertNotEquals(h.partners(a).get(0), first);
        // the old pair rode together and got out at different stations
        assertNotEquals(a.meeting().place(), first.meeting().place());
        // each got out at the same second as the new partner
        assertEquals(4, out.size());
        for (Runner r : h.runners()) assertEquals(out.get(r.id), out.get(h.partners(r).get(0).id), r.name);
    }

    @Test
    void theTrainRidesOnUntilEverybodyInItHasAPartner() {
        Hunt h = new Hunt(data(ring(6, 1000), 6), 5);
        for (String id : List.of("a", "b", "c", "d")) h.join(id, id.toUpperCase(), lobby(), 0);
        h.start(0);
        run(h, 0, 40_000);
        Runner a = h.runner("a");
        h.answer("a", "Schnee", 41_000);
        // a and b ride; c and d are still at their station: nobody new is free
        List<Note> n = run(h, 41_000, 160_000);
        assertEquals(State.RIDE, h.state(a));
        assertTrue(kinds(n, "a").contains(Kind.LOOKING));
        Runner c = h.runners().stream().filter(r -> h.state(r) == State.TOGETHER).findFirst().get();
        h.answer(c.id, "Schnee", 161_000);
        n = run(h, 161_000, 161_000);
        assertNotNull(a.meeting());
        // c and d still have to board and ride their half minute: a waits for them in the train
        n = run(h, 162_000, 185_000);
        assertEquals(State.RIDE, h.state(a));
        n = run(h, 186_000, 260_000);
        assertEquals(State.TOGETHER, h.state(a));
        assertEquals(1, h.partners(a).size());
    }

    @Test
    void whoDoesNotStepInIsTakenAlongWhenTheTimeToBoardIsOver() {
        Hunt h = two();
        h.start(0);
        h.tick(0);
        h.inCar("a", true);
        h.tick(60_000);
        h.drain();
        assertEquals(State.BOARD, h.state(h.runner("a")));
        // the lobby waits two minutes
        h.tick(120_000);
        List<Note> n = h.drain();
        assertEquals(List.of(Kind.DEPART), kinds(n, "b"));
        assertEquals(State.RIDE, h.state(h.runner("b")));
    }

    @Test
    void whoIsLeftAloneAtTheStationRidesOn() {
        Hunt h = new Hunt(data(ring(4, 1000), 4), 9);
        h.join("a", "A", lobby(), 0);
        h.join("b", "B", lobby(), 0);
        h.start(0);
        run(h, 0, 3000);
        // a's train arrives (the partner is still in the lobby, held there by b's game): a waits in the car
        h.leave("b", 4000);
        List<Note> n = run(h, 4000, 40_000);
        Runner a = h.runner("a");
        assertTrue(kinds(n, "a").contains(Kind.PARTNER_LOST), n.toString());
        assertNull(a.meeting());
        assertEquals(State.RIDE, h.state(a));
    }

    @Test
    void nobodyIsPairedTwiceWhileOthersAreFree() {
        Hunt h = new Hunt(data(ring(8, 1000), 8), 4);
        for (int i = 0; i < 6; i++) h.join("p" + i, "P" + i, lobby(), 0);
        h.start(0);
        long t = 0;
        for (int round = 0; round < 5; round++) {
            run(h, t, t + 40_000);
            t += 41_000;
            for (Runner r : h.runners()) if (h.state(r) == State.TOGETHER) h.answer(r.id, "Schnee", t);
            run(h, t, t + 60_000);
            t += 61_000;
        }
        // six players meet everybody within the first rounds; a repeat only comes once both waited the repeat time
        int twice = 0;
        for (Runner r : h.runners()) for (String o : r.met()) if (r.timesMet(o) > 1) twice++;
        assertTrue(twice / 2 <= 1, "pairs met twice: " + twice / 2);
        for (Runner r : h.runners()) assertTrue(r.contacts() >= 4, r.name + " " + r.contacts());
    }

    @Test
    void theOddOneJoinsAPairAsTheThird() {
        Hunt h = new Hunt(data(ring(6, 1000), 6), 2);
        for (String id : List.of("a", "b", "c")) h.join(id, id.toUpperCase(), lobby(), 0);
        h.start(0);
        List<Note> n = run(h, 0, 60_000);
        long trios = h.runners().stream().filter(r -> r.trios() > 0).count();
        assertEquals(1, trios);
        Runner a = h.runner("a");
        assertEquals(State.TOGETHER, h.state(a), n.toString());
        assertEquals(2, h.partners(a).size());
    }

    @Test
    void neverPairsAreKeptApart() {
        Hunt h = new Hunt(data(ring(4, 1000), 4), 1);
        h.never("A", "B", true);
        h.join("a", "A", lobby(), 0);
        h.join("b", "B", lobby(), 0);
        h.start(0);
        run(h, 0, 400_000);
        assertNull(h.runner("a").meeting());
    }

    @Test
    void hintAfterFourMinutesSolutionAfterEight() {
        Hunt h = two();
        h.start(0);
        run(h, 0, 40_000);
        long together = h.runner("a").meeting().togetherSince();
        List<Note> n = run(h, 41_000, together + 240_000);
        assertTrue(kinds(n, "a").contains(Kind.HINT_READY));
        assertTrue(h.hint("b"));
        n = run(h, together + 241_000, together + 480_000);
        assertTrue(kinds(n, "a").contains(Kind.SOLUTION));
        assertEquals(1, h.runner("a").helped());
    }

    @Test
    void theFinaleBringsEveryTrainToTheLobbyAndTheTreasureOpens() {
        Hunt h = new Hunt(data(ring(6, 1000), 6), 6);
        for (String id : List.of("a", "b", "c")) h.join(id, id.toUpperCase(), lobby(), 0);
        h.start(0);
        run(h, 0, 2000);
        h.finale(3000);
        List<Note> n = run(h, 3000, 40_000);
        for (Runner r : h.runners()) {
            assertTrue(r.finale(), r.name);
            assertTrue(r.inLobby(), r.name + " " + h.state(r));
            assertEquals(State.FINALE, h.state(r));
        }
        assertTrue(kinds(n, "a").contains(Kind.ARRIVE));
        for (Runner r : h.runners()) h.move(r.id, at(1, 1), true, 41_000);
        h.tick(41_000);
        assertEquals(Hunt.Phase.DONE, h.phase());
    }

    @Test
    void aPairAtItsPuzzleFinishesInTheFinaleAndThenRidesToTheLobby() {
        Hunt h = two();
        h.start(0);
        run(h, 0, 40_000);
        h.finale(41_000);
        assertEquals(State.TOGETHER, h.state(h.runner("a")));
        h.answer("a", "Schnee", 50_000);
        run(h, 50_000, 51_000);
        assertEquals(State.RIDE, h.state(h.runner("a")));
        run(h, 52_000, 90_000);
        assertEquals(State.FINALE, h.state(h.runner("a")));
    }

    @Test
    void codesAreDrawnAnewForEveryVisitAndFillTheText() {
        EventData.Riddle r = new EventData.Riddle(EventData.Type.ANSWER,
                List.of(new EventData.Piece(new JsonPrimitive("Vorne {c1}{c2}"), "", 0), new EventData.Piece(new JsonPrimitive("Hinten {c3}{c4}"), "", 0)),
                List.of("{code}"), null, null, 4, 5, List.of(), "", List.of(), "", List.of(), 0);
        EventData.Station s = new EventData.Station("tresor", new JsonPrimitive("Tresor"), at(0, 0), List.of(r));
        Hunt h = new Hunt(data(List.of(s), 1), 77);
        h.join("a", "A", lobby(), 0);
        h.join("b", "B", lobby(), 0);
        h.start(0);
        run(h, 0, 40_000);
        Puzzle p = h.runner("a").meeting().puzzle();
        assertEquals(4, p.code.length());
        String front = p.text("Vorne {c1}{c2}", 0, e -> e.getAsString()), back = p.text("Hinten {c3}{c4}", 1, e -> e.getAsString());
        assertEquals("Vorne " + p.code.substring(0, 2), front);
        assertEquals("Hinten " + p.code.substring(2), back);
        assertEquals(Hunt.Answer.WRONG, h.answer("a", p.code.equals("0000") ? "1111" : "0000", 41_000));
        assertEquals(Hunt.Answer.RIGHT, h.answer("a", p.code, 47_000));
        // codes differ from visit to visit
        Set<String> codes = new java.util.HashSet<>();
        for (int i = 0; i < 20; i++) codes.add(new Puzzle_(s, r, i).code);
        assertTrue(codes.size() > 15);
    }

    /** A puzzle made outside a hunt, for the tests. */
    static final class Puzzle_ {
        final String code;

        Puzzle_(EventData.Station s, EventData.Riddle r, long seed) {
            Hunt h = new Hunt(data(List.of(s), 1), seed);
            h.join("a", "A", lobby(), 0);
            h.join("b", "B", lobby(), 0);
            h.start(0);
            h.tick(0);
            code = h.runner("a").meeting().puzzle().code;
        }
    }

    static Map<String, EventData.Anchor> anchors(String... ids) {
        Map<String, EventData.Anchor> out = new java.util.LinkedHashMap<>();
        for (int i = 0; i < ids.length; i++) out.put(ids[i], new EventData.Anchor(ids[i], at(i, 0), new JsonPrimitive("der " + ids[i] + " Knopf")));
        return out;
    }

    @Test
    void buttonsCountWhenBothArePressedWithinTheWindow() {
        EventData.Riddle r = new EventData.Riddle(EventData.Type.BUTTONS,
                List.of(new EventData.Piece(new JsonPrimitive("Drück {partner}"), "", 0), new EventData.Piece(new JsonPrimitive("Drück {partner}"), "", 0)),
                List.of(), null, null, 0, 5, List.of("rot", "blau", "gruen"), "", List.of(), "", List.of(), 0);
        EventData.Station s = new EventData.Station("knoepfe", new JsonPrimitive("K"), at(0, 0), 18, null, List.of(), anchors("rot", "blau", "gruen"), List.of(r));
        Hunt h = new Hunt(data(List.of(s), 1), 8);
        h.join("a", "A", lobby(), 0);
        h.join("b", "B", lobby(), 0);
        h.start(0);
        run(h, 0, 40_000);
        Hunt.Meeting m = h.runner("a").meeting();
        Puzzle p = m.puzzle();
        String ma = p.mine(0).get(0), mb = p.mine(1).get(0);
        assertNotEquals(ma, mb);
        assertEquals("Drück der " + mb + " Knopf", p.text("Drück {partner}", 0, e -> e.getAsString()));
        String wrong = List.of("rot", "blau", "gruen").stream().filter(x -> !x.equals(ma) && !x.equals(mb)).findFirst().get();
        assertEquals(Hunt.Answer.NOT_IN_BOOK, h.answer("a", "x", 40_000));
        assertFalse(h.press("knoepfe", ma, 41_000));
        assertFalse(h.press("knoepfe", wrong, 42_000));
        // too far apart
        assertFalse(h.press("knoepfe", mb, 47_000));
        assertTrue(h.press("knoepfe", ma, 49_000));
        assertTrue(kinds(h.drain(), "a").contains(Kind.SOLVED));
    }

    @Test
    void platesAndItems() {
        EventData.Riddle plates = new EventData.Riddle(EventData.Type.PLATES, List.of(new EventData.Piece(new JsonPrimitive("{mine}"), "", 0),
                new EventData.Piece(new JsonPrimitive("{mine}"), "", 0)), List.of(), null, null, 0, 5, List.of(), "", List.of(), "", List.of("p1", "p2", "p3", "p4"), 2);
        EventData.Riddle item = new EventData.Riddle(EventData.Type.ITEM, List.of(new EventData.Piece(new JsonPrimitive("Es liegt {hidden}"), "", 0),
                new EventData.Piece(new JsonPrimitive("Bring es {target}"), "", 0)), List.of(), null, null, 0, 5, List.of(), "minecraft:blaze_rod",
                List.of("p1", "p2"), "p3", List.of(), 0);
        EventData.Station s = new EventData.Station("platten", new JsonPrimitive("P"), at(0, 0), 18, null, List.of(), anchors("p1", "p2", "p3", "p4"),
                List.of(plates, item));
        Hunt h = new Hunt(data(List.of(s), 1), 10);
        h.join("a", "A", lobby(), 0);
        h.join("b", "B", lobby(), 0);
        h.start(0);
        run(h, 0, 40_000);
        Puzzle p = h.runner("a").meeting().puzzle();
        if (p.riddle.type() == EventData.Type.PLATES) {
            assertEquals(2, p.chosen().size());
            assertFalse(h.plates("platten", Set.of(p.chosen().get(0)), 41_000));
            assertTrue(h.plates("platten", new java.util.HashSet<>(List.of(p.chosen().get(0), p.chosen().get(1), "p4")), 42_000));
        } else {
            assertTrue(p.hidden.equals("p1") || p.hidden.equals("p2"));
            assertTrue(h.delivered("platten", 42_000));
        }
        assertTrue(kinds(h.drain(), "a").contains(Kind.SOLVED));
    }

    @Test
    void aPuzzleOfConditionsDrawsAVariantThatFillsPiecesCommandsAndConditions() throws Exception {
        java.nio.file.Path root = java.nio.file.Files.createTempDirectory("event");
        java.nio.file.Files.createDirectories(root.resolve("stations"));
        java.nio.file.Files.writeString(root.resolve("event.json"), "{\"lobby\": {\"dim\": \"kronwerke:event\", \"x\": 0, \"y\": 64, \"z\": 30}}");
        java.nio.file.Files.writeString(root.resolve("treasure.json"), "{\"pos\": [0, 64, 0]}");
        java.nio.file.Files.writeString(root.resolve("stations/lampen.json"), """
                {"name": "Lampen", "pos": [1000.5, 64, 0.5], "origin": [990, 60, -10],
                 "riddles": [{"type": "all", "hold": 20,
                   "pieces": ["Die Lampe ist {color1}.", "Leg {item} in die Truhe."],
                   "variants": [
                     {"vars": {"color1": "rot", "item": "minecraft:apple"}, "setup": ["setblock ~1 ~0 ~1 minecraft:red_wool"], "reset": ["setblock ~1 ~0 ~1 minecraft:air"]},
                     {"vars": {"color1": "blau", "item": "minecraft:bread"}, "setup": ["setblock ~1 ~0 ~1 minecraft:blue_wool"], "reset": ["setblock ~1 ~0 ~1 minecraft:air"]}],
                   "conditions": [
                     {"block": [3, 1, 4], "is": "minecraft:lever", "state": {"powered": "true"}},
                     {"signal": [5, 1, 5], "min": 7},
                     {"container": [2, 1, 2], "item": "{item}", "count": 1},
                     {"player": "B", "area": [[0, 0, 0], [3, 3, 3]]}]}]}
                """);
        EventData d = EventData.read(root);
        assertTrue(d.problems().stream().noneMatch(p -> p.contains("lampen") && !p.contains("(/kw event")), d.problems().toString());
        EventData.Station st = d.station("lampen");
        assertEquals(990, st.origin().x());
        EventData.Riddle r = st.riddles().get(0);
        assertEquals(EventData.Type.CONDITIONS, r.type());
        assertEquals(20, r.hold());
        Hunt h = new Hunt(new EventData(d.rules(), d.stations(), new EventData.Trains(null, List.of(), List.of()), d.treasure(), List.of()), 3);
        h.join("a", "A", lobby(), 0);
        h.join("b", "B", lobby(), 0);
        h.start(0);
        run(h, 0, 40_000);
        Puzzle p = h.runner("a").meeting().puzzle();
        String color = p.variant.vars().get("color1");
        assertEquals("Die Lampe ist " + color + ".", p.text("Die Lampe ist {color1}.", 0, e -> e.getAsString()));
        assertTrue(p.setup().get(0).contains(color.equals("rot") ? "red_wool" : "blue_wool"));
        assertEquals(p.variant.vars().get("item"), p.conditions().get(2).get("item").getAsString());
        assertEquals(Hunt.Answer.NOT_IN_BOOK, h.answer("a", "x", 41_000));
        assertTrue(h.held("lampen", 42_000));
    }

    @Test
    void aPuzzleDraftReadsAsAStation() throws Exception {
        java.nio.file.Path root = java.nio.file.Files.createTempDirectory("event");
        java.nio.file.Files.createDirectories(root.resolve("stations"));
        java.nio.file.Files.writeString(root.resolve("event.json"), "{}");
        Map<String, String> pack = Map.of("stations/01.json", """
                {"id": "01_x", "title": {"de": "Kabel", "en": "Wires"}, "family": "talk", "difficulty": 2, "minutes": 5, "size": [32, 48, 32],
                 "spawns": {"A": [12, 1, 29], "B": [20, 1, 29]},
                 "car": {"origin": [10, 0, 32], "rotation": "none"},
                 "setup": "kwevent:setup/01", "reset": "kwevent:reset/01", "on_solve": ["function kwevent:solve/01"],
                 "variants": [{"id": "V1", "args": {"w": "minecraft:red_wool", "s1": 3, "on": "true", "word": "Schnee"}, "text": {"r1": {"de": "die Mütze {s1}", "en": "the cap {s1}"}}}],
                 "solve": {"conditions": [{"type": "block_state", "pos": [2, 6, 9], "block": "minecraft:lever", "properties": {"powered": "{on}"}},
                                          {"type": "players_in", "roles": ["B", "C"], "area": [[1, 1, 1], [14, 3, 4]]},
                                          {"type": "container", "pos": [16, 1, 16], "item": "{w}", "count": 1, "handler": false},
                                          {"type": "item_in", "item": "minecraft:cobblestone", "area": [["{s1}", 1, 2], [5, 2, 6]]}], "hold_ticks": 20},
                 "pieces": {"A": {"de": "a", "en": "a"}, "B": {"de": "b", "en": "b"}, "C": {"de": "c", "en": "c"}},
                 "hints": [{"de": "h1", "en": "h1"}, {"de": "h2", "en": "h2"}], "solution": {"de": "Hebel {s1}", "en": "lever {s1}"},
                 "cleanup_items": ["minecraft:snowball"],
                 "box": {"dim": "kronwerke:testworld", "origin": [1100, 70, -150]}, "origin_abs": [1100, 70, -150]}
                """, "stations/03.json", """
                {"size": [32, 48, 32], "variants": [{"args": {"word": "Glühwein"}}], "setup": "kwevent:setup/03",
                 "solve": {"conditions": [{"type": "answer", "answers": ["{word}"]}]},
                 "pieces": {"A": "a", "B": "b"}, "origin_abs": [200, 70, 150]}
                """);
        EventData d = EventData.read(root, pack);
        EventData.Station st = d.station("01");
        assertNotNull(st, d.problems().toString());
        assertEquals(new Pos("kronwerke:testworld", 1100, 70, -150), st.origin());
        // car.nbt at [10, 0, 32]: its middle floor block 6 along and 3 across, the front east, the doors on the box's side
        assertEquals(new Pos("kronwerke:testworld", 1116, 70, -115), st.car().anchor());
        assertEquals(3, st.car().facing());
        int[] entry = de.kronwerke.core.event.logic.CarMath.door(st.car(), d.rules().car(), d.rules().car().entry());
        assertEquals(List.of(1116, 71, -118), List.of(entry[0], entry[1], entry[2]));
        EventData.Spawn a = st.meta().spawns().get("A");
        assertEquals(12.5, a.x());
        assertEquals(180f, a.yaw());
        assertEquals(List.of("minecraft:snowball"), st.meta().takeBack());
        EventData.Riddle r = st.riddles().get(0);
        assertEquals(EventData.Type.CONDITIONS, r.type());
        assertEquals(20, r.hold());
        assertEquals(3, r.pieces().size());
        assertEquals(2, r.hints().size());
        assertEquals("B|C", r.conditions().get(1).get("player").getAsString());
        assertEquals("function kwevent:setup/01 {\"w\":\"minecraft:red_wool\",\"s1\":3,\"on\":\"true\",\"word\":\"Schnee\"}", r.variants().get(0).setup().get(0));
        assertEquals(List.of("function kwevent:reset/01"), r.reset());
        Puzzle p = new Puzzle(st, r, 2, new Random(1));
        assertEquals("true", p.conditions().get(0).getAsJsonObject("state").get("powered").getAsString());
        assertEquals("Wish: the cap 3", p.text("Wish: {r1}", 0, e -> e.isJsonObject() ? e.getAsJsonObject().get("en").getAsString() : e.getAsString()));
        assertEquals("3", p.conditions().get(3).getAsJsonArray("area").get(0).getAsJsonArray().get(0).getAsString());
        EventData.Station s3 = d.station("03");
        assertEquals(EventData.Type.ANSWER, s3.riddles().get(0).type());
        assertTrue(new Puzzle(s3, s3.riddles().get(0), 2, new Random(1)).answer("gluehwein"));
    }

    @Test
    void theDatapacksStationsJoinTheFoldersAndTheFolderWins() throws Exception {
        java.nio.file.Path root = java.nio.file.Files.createTempDirectory("event");
        java.nio.file.Files.createDirectories(root.resolve("stations"));
        java.nio.file.Files.writeString(root.resolve("event.json"), "{}");
        java.nio.file.Files.writeString(root.resolve("stations/a.json"), "{\"name\": \"folder\", \"pos\": [0, 64, 0], \"riddles\": [{\"pieces\": [\"x\", \"y\"], \"answers\": [\"z\"]}]}");
        Map<String, String> pack = Map.of(
                "stations/a.json", "{\"name\": \"pack\", \"pos\": [0, 64, 0], \"riddles\": [{\"pieces\": [\"x\", \"y\"], \"answers\": [\"z\"]}]}",
                "stations/b.json", "{\"name\": \"pack b\", \"pos\": [500, 64, 0], \"riddles\": [{\"pieces\": [\"x\", \"y\"], \"answers\": [\"z\"]}]}",
                "treasure.json", "{\"pos\": [0, 80, 6]}",
                "lobby.json", "{\"area\": [[[10, 60, 10], [-10, 90, -10]]]}");
        EventData d = EventData.read(root, pack);
        assertEquals(2, d.stations().size());
        assertEquals("folder", d.station("a").name().getAsString());
        assertEquals("pack b", d.station("b").name().getAsString());
        assertEquals("kronwerke:testworld", d.station("b").pos().dim());
        assertNotNull(d.treasure().pos());
        // where the players may walk: the corners in any order; a station without an area holds nobody
        assertTrue(EventData.holds(d.lobby().area(), 0, 65, -9));
        assertFalse(EventData.holds(d.lobby().area(), 0, 65, -11));
        assertTrue(EventData.holds(d.station("b").meta().area(), 900, 0, 900));
        // without the folder's event.json nothing runs, whatever the packs carry
        assertTrue(EventData.read(root.resolve("nothing"), pack).stations().isEmpty());
    }

    @Test
    void whatWasDoneSurvivesARestart() {
        Hunt h = two();
        h.start(0);
        run(h, 0, 40_000);
        h.answer("a", "schnee", 41_000);
        h.never("A", "C", true);
        JsonObject saved = JsonParser.parseString(h.save(50_000).toString()).getAsJsonObject();
        Hunt again = new Hunt(data(ring(4, 1000), 4), 12);
        again.restore(saved);
        assertEquals(Hunt.Phase.SPREAD, again.phase());
        assertEquals(State.OFFLINE, again.state(again.runner("a")));
        again.join("a", "A", at(0, 0), 51_000);
        assertEquals(1, again.runner("a").contacts());
        assertEquals(1, again.runner("a").visited().size());
        assertTrue(again.runner("a").inLobby());
        assertEquals(State.BOARD, again.state(again.runner("a")));
        assertTrue(again.neverPairs().contains("a|c"));
    }

    @Test
    void theExampleFolderReads() throws Exception {
        java.nio.file.Path root = java.nio.file.Path.of("event");
        if (!java.nio.file.Files.isDirectory(root)) return;
        EventData d = EventData.read(root);
        List<String> real = d.problems().stream().filter(p -> !p.contains("(/kw event")).toList();
        assertTrue(real.isEmpty(), "problems: " + d.problems());
        assertTrue(d.stations().size() >= 2);
        Random rnd = new Random(1);
        for (EventData.Station s : d.stations()) {
            assertTrue(s.riddles().size() >= 2, s.id() + " has variants");
            for (EventData.Riddle r : s.riddles()) assertTrue(r.pieces().size() >= 2);
        }
        assertNotNull(d.treasure().pos());
    }
}
