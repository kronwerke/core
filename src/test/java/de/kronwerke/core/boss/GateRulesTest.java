package de.kronwerke.core.boss;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The boss gate's list as the server config writes it, and when a boss may come. */
class GateRulesTest {
    /** A door like LockedDimensions': the dimension opens with the stage the table names. */
    private static Predicate<String> doors(Map<String, Integer> table, int stageNow) {
        return dim -> stageNow >= table.getOrDefault(dim, 0);
    }

    @Test
    void theWitherWaitsForTheNether() {
        List<String> problems = new ArrayList<>();
        var gate = GateRules.parse(List.of("minecraft:wither=minecraft:the_nether"), problems);
        assertTrue(problems.isEmpty(), problems.toString());
        GateRules.Wait w = gate.get("minecraft:wither");
        assertTrue(w.isDimension());
        assertEquals("minecraft:the_nether", w.dimension());

        Map<String, Integer> nether2 = Map.of("minecraft:the_nether", 2);
        assertFalse(GateRules.open(w, 1, doors(nether2, 1)));
        assertTrue(GateRules.open(w, 2, doors(nether2, 2)));
        assertTrue(GateRules.open(w, 5, doors(nether2, 5)));

        // the Nether moved to stage 3: the wither moves with it, nothing in the gate changes
        Map<String, Integer> nether3 = Map.of("minecraft:the_nether", 3);
        assertFalse(GateRules.open(w, 2, doors(nether3, 2)));
        assertTrue(GateRules.open(w, 3, doors(nether3, 3)));

        // a Nether no stage locks is open from the start
        assertTrue(GateRules.open(w, 1, doors(Map.of(), 1)));
    }

    @Test
    void stagesInEveryForm() {
        List<String> problems = new ArrayList<>();
        var gate = GateRules.parse(List.of(
                "cataclysm:ignis = kronwerke:stage3",
                "cataclysm:the_harbinger=stage4",
                "cataclysm:scylla=2"), problems);
        assertTrue(problems.isEmpty(), problems.toString());
        assertEquals(GateRules.Wait.stage("kronwerke:stage3", 3), gate.get("cataclysm:ignis"));
        assertEquals(GateRules.Wait.stage("kronwerke:stage4", 4), gate.get("cataclysm:the_harbinger"));
        assertEquals(GateRules.Wait.stage("kronwerke:stage2", 2), gate.get("cataclysm:scylla"));

        Predicate<String> none = dim -> {
            throw new AssertionError("a stage asks no door");
        };
        assertFalse(GateRules.open(gate.get("cataclysm:ignis"), 2, none));
        assertTrue(GateRules.open(gate.get("cataclysm:ignis"), 3, none));
    }

    @Test
    void badLinesAreNamedAndSkipped() {
        List<String> problems = new ArrayList<>();
        var gate = GateRules.parse(List.of(
                "minecraft:wither",
                "=minecraft:the_nether",
                "wither=minecraft:the_nether",
                "minecraft:wither=",
                "minecraft:wither=The Nether",
                "minecraft:ender_dragon=minecraft:the_end"), problems);
        assertEquals(5, problems.size(), problems.toString());
        assertEquals(1, gate.size());
        assertNull(gate.get("minecraft:wither"));
        assertEquals("minecraft:the_end", gate.get("minecraft:ender_dragon").dimension());
    }

    @Test
    void theLastLineOfABossCounts() {
        var gate = GateRules.parse(List.of("minecraft:wither=minecraft:the_nether", "minecraft:wither=kronwerke:stage4"), new ArrayList<>());
        assertEquals(4, gate.get("minecraft:wither").number());
    }
}
