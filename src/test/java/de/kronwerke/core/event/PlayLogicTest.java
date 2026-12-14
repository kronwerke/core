package de.kronwerke.core.event;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import de.kronwerke.core.event.logic.PlayMap;
import de.kronwerke.core.event.logic.Sight;
import de.kronwerke.core.event.logic.Walk;

/** What the text players of the test see and how they walk, on a made-up grid of blocks. */
class PlayLogicTest {
    /** A flat floor at y=63 with solid blocks where set, and glass that lets the eye through. */
    static final class World implements Walk.Ground, Sight.Blocks {
        final Set<String> solid = new HashSet<>(), glass = new HashSet<>(), ladder = new HashSet<>();

        World ladder(int x, int y, int z) {
            ladder.add(x + "," + y + "," + z);
            return this;
        }

        @Override
        public boolean climb(int x, int y, int z) {
            return ladder.contains(x + "," + y + "," + z);
        }

        World wall(int x, int y, int z) {
            solid.add(x + "," + y + "," + z);
            return this;
        }

        World glass(int x, int y, int z) {
            glass.add(x + "," + y + "," + z);
            return wall(x, y, z);
        }

        boolean solid(int x, int y, int z) {
            return y <= 63 || solid.contains(x + "," + y + "," + z);
        }

        @Override
        public boolean free(int x, int y, int z) {
            return !solid(x, y, z);
        }

        @Override
        public boolean floor(int x, int y, int z) {
            return solid(x, y, z);
        }

        @Override
        public boolean stops(int x, int y, int z, double fx, double fy, double fz, double tx, double ty, double tz) {
            return solid(x, y, z) && !glass.contains(x + "," + y + "," + z);
        }
    }

    @Test
    void aWallHidesWhatIsBehindItAndGlassDoesNot() {
        World w = new World().wall(3, 64, 0).wall(3, 65, 0).glass(0, 65, 3).glass(0, 64, 3);
        // eye at 0.5 65.62 0.5 looking east: the wall at x=3 stops the ray to x=6
        int[] hit = Sight.first(0.5, 65.62, 0.5, 6.5, 65.5, 0.5, w);
        assertArrayEquals(new int[] {3, 65, 0}, hit);
        assertFalse(Sight.sees(0.5, 65.62, 0.5, 6.5, 65.5, 0.5, 6, 65, 0, w));
        // the wall itself is seen
        assertTrue(Sight.sees(0.5, 65.62, 0.5, 3.5, 65.5, 0.5, 3, 65, 0, w));
        // through glass to the south
        assertNull(Sight.first(0.5, 65.62, 0.5, 0.5, 65.5, 6.5, w));
        // the floor next to the wall, seen from above
        assertTrue(Sight.sees(0.5, 65.62, 0.5, 2.5, 64.05, 0.5, 2, 64, 0, w));
    }

    @Test
    void theRayStopsAtTheFloorWhenAimedBelowIt() {
        World w = new World();
        // the ray sinks below y=64 at z 6.6: the floor block there stops it
        assertArrayEquals(new int[] {0, 63, 6}, Sight.first(0.5, 65.62, 0.5, 0.5, 63.5, 8.5, w));
    }

    @Test
    void aWalkGoesRoundAWall() {
        World w = new World();
        for (int z = -3; z <= 3; z++) w.wall(2, 64, z).wall(2, 65, z);
        List<int[]> path = Walk.path(w, 0, 64, 0, 4, 64, 0, true, 48, 20000);
        assertNotNull(path);
        assertArrayEquals(new int[] {4, 64, 0}, path.get(path.size() - 1));
        for (int[] p : path) assertFalse(p[0] == 2 && Math.abs(p[2]) <= 3, "through the wall at " + p[0] + " " + p[2]);
    }

    @Test
    void aWalkJumpsOneBlockButNotTwo() {
        World w = new World().wall(1, 64, 0);
        List<int[]> up = Walk.path(w, 0, 64, 0, 1, 65, 0, true, 8, 2000);
        assertNotNull(up);
        assertArrayEquals(new int[] {1, 65, 0}, up.get(0));
        World tower = new World().wall(1, 64, 0).wall(1, 65, 0);
        assertNull(Walk.path(tower, 0, 64, 0, 1, 66, 0, true, 8, 2000));
    }

    @Test
    void aTowerIsClimbedByItsLadder() {
        World w = new World();
        for (int y = 64; y <= 68; y++) w.wall(1, y, 0);
        assertNull(Walk.path(w, 0, 64, 0, 1, 69, 0, true, 8, 2000));
        for (int y = 64; y <= 68; y++) w.ladder(0, y, 0);
        List<int[]> up = Walk.path(w, 0, 64, 0, 1, 69, 0, true, 8, 2000);
        assertNotNull(up);
        assertArrayEquals(new int[] {0, 65, 0}, up.get(0));
        assertArrayEquals(new int[] {1, 69, 0}, up.get(up.size() - 1));
        // and down again from the top, through the hole over the ladder
        List<int[]> down = Walk.path(w, 1, 69, 0, 0, 64, 0, true, 8, 2000);
        assertNotNull(down);
        assertArrayEquals(new int[] {0, 68, 0}, down.get(0));
        assertArrayEquals(new int[] {0, 64, 0}, down.get(down.size() - 1));
    }

    @Test
    void aClosedRoomHasNoWayOut() {
        World w = new World();
        for (int i = -2; i <= 2; i++) {
            for (int y = 64; y <= 66; y++) w.wall(i, y, -2).wall(i, y, 2).wall(-2, y, i).wall(2, y, i);
        }
        assertNull(Walk.path(w, 0, 64, 0, 6, 64, 0, true, 48, 20000));
    }

    @Test
    void aGoalThatIsABlockIsReachedNextToIt() {
        World w = new World().wall(5, 64, 0).wall(5, 65, 0);
        List<int[]> path = Walk.path(w, 0, 64, 0, 5, 64, 0, true, 48, 20000);
        assertNotNull(path);
        int[] end = path.get(path.size() - 1);
        assertTrue(Math.abs(end[0] - 5) <= 1 && Math.abs(end[2]) <= 1);
        // without a height: any standing place of the column
        List<int[]> col = Walk.path(new World(), 0, 64, 0, 3, 0, 3, false, 48, 20000);
        assertNotNull(col);
        assertArrayEquals(new int[] {3, 64, 3}, col.get(col.size() - 1));
    }

    @Test
    void theMapShowsOnlyWhatItUsesInItsLegend() {
        PlayMap map = new PlayMap();
        char red = map.letter("Red Wool", false);
        char glass = map.letter("Glass", true);
        assertEquals('a', red);
        assertEquals('B', glass);
        assertEquals('a', map.letter("Red Wool", false));
        String out = map.render(2, (dx, dz) -> dz == -2 ? PlayMap.WALL : dx == 1 && dz == 0 ? red : dx == -1 && dz == 1 ? glass : dz == 2 ? PlayMap.UNSEEN : PlayMap.FLOOR);
        String[] rows = out.split("\n");
        assertEquals("#####", rows[0]);
        assertEquals("..@a.", rows[2]);
        assertEquals(".B...", rows[3]);
        // the empty row at the bottom is left out, the top row is the first
        assertEquals(-2, map.top());
        String legend = rows[4];
        assertTrue(legend.contains("@=du"));
        assertTrue(legend.contains("#=Wand"));
        assertTrue(legend.contains("a=Red Wool"));
        assertTrue(legend.contains("B=Glass (Block)"));
        assertFalse(legend.contains("P="));
        assertFalse(legend.contains("~="));
    }
}
