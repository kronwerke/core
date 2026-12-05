package de.kronwerke.core.village;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import de.kronwerke.core.village.logic.LockRule;
import de.kronwerke.core.village.logic.QuestDef;
import org.junit.jupiter.api.Test;

/**
 * The repository's own village data (npc/) as the server reads it: every conversation, quest
 * and lock reads, and every unlock a quest gives lifts a lock. tools/npc/check.py looks further;
 * this is the server's own parser on the same files.
 */
class VillageDataTest {
    @Test
    void theRepositorysDataReadsWithoutProblems() {
        Path npc = Path.of("npc");
        assertTrue(Files.isDirectory(npc), "run from the repository's root");
        Village.Data d = Village.read(npc);
        assertEquals(java.util.List.of(), d.problems());
        assertFalse(d.quests().isEmpty());
        for (QuestDef q : d.quests().values()) {
            for (var r : q.rewards()) {
                if (!r.has("unlock")) continue;
                LockRule lock = d.lockOf(r.get("unlock").getAsString());
                assertTrue(lock != null, q.id() + " gives " + r.get("unlock") + ", which lifts no lock");
            }
        }
        for (String kind : d.byKind().keySet()) assertTrue(d.talks().containsKey(kind), kind + " has quests but no conversation");
    }
}
