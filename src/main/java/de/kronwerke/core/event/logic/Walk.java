package de.kronwerke.core.event.logic;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * The way on foot for the text players of the hunt's test (event/EventPlay): A* over the
 * blocks a player can stand in, the way a player walks: level, one block up (a jump), down
 * as far as three blocks, diagonally only where both sides are free, up and down ladders,
 * across water at its surface. Closed doors are walls,
 * open ones are passages; what is a wall the caller decides. The way found is a list of
 * blocks to walk through; the walking itself is the game's (gravity, collisions).
 */
public final class Walk {
    private Walk() {
    }

    /** The world as the walker sees it. */
    public interface Ground {
        /** A body fits into this block (air, a carpet, an open door, a plate). */
        boolean free(int x, int y, int z);

        /** One can stand on top of this block. */
        boolean floor(int x, int y, int z);

        /** A ladder or a vine: one holds on in it and climbs. */
        default boolean climb(int x, int y, int z) {
            return false;
        }

        /** How far down one dares to walk off an edge (the event world has no fall damage). */
        default int drop() {
            return 3;
        }

        /** Water: one swims in it. */
        default boolean water(int x, int y, int z) {
            return false;
        }
    }

    /** Whether a player can stand with their feet in x y z: on a floor, holding on to a ladder, or swimming with the head out of the water. */
    public static boolean stand(Ground g, int x, int y, int z) {
        if (!g.free(x, y, z) || !g.free(x, y + 1, z)) return false;
        return g.floor(x, y - 1, z) || g.climb(x, y, z) || (g.water(x, y, z) && !g.water(x, y + 1, z));
    }

    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    private record Node(int x, int y, int z) {
    }

    private record Open(Node n, double f) {
    }

    /**
     * The blocks to walk through from the feet block to the goal, the start left out; an empty
     * list when already there, null when there is no way within range (blocks from the start
     * on every side) and maxNodes looked at. With hasY false the goal is any height of the
     * column x z. When the goal itself is no place to stand (a chest, a wall), a place next
     * to it counts.
     */
    public static List<int[]> path(Ground g, int sx, int sy, int sz, int tx, int ty, int tz, boolean hasY, int range, int maxNodes) {
        Node start = new Node(sx, sy, sz);
        boolean exact = hasY ? stand(g, tx, ty, tz) : column(g, tx, sy, tz, range);
        Map<Node, Node> from = new HashMap<>();
        Map<Node, Double> cost = new HashMap<>();
        PriorityQueue<Open> open = new PriorityQueue<>((a, b) -> Double.compare(a.f, b.f));
        cost.put(start, 0.0);
        open.add(new Open(start, 0));
        int looked = 0;
        while (!open.isEmpty() && looked < maxNodes) {
            Open o = open.poll();
            Node n = o.n;
            double c = cost.get(n);
            if (o.f > c + h(n, tx, ty, tz, hasY) + 1e-9) continue;
            looked++;
            if (goal(n, tx, ty, tz, hasY, exact)) return back(from, n, start);
            // up and down a ladder
            if ((g.climb(n.x, n.y, n.z) || g.climb(n.x, n.y + 1, n.z)) && stand(g, n.x, n.y + 1, n.z)) step(open, cost, from, n, new Node(n.x, n.y + 1, n.z), c + 1.5, tx, ty, tz, hasY);
            if (g.climb(n.x, n.y - 1, n.z) && stand(g, n.x, n.y - 1, n.z)) step(open, cost, from, n, new Node(n.x, n.y - 1, n.z), c + 1, tx, ty, tz, hasY);
            for (int[] d : DIRS) {
                int nx = n.x + d[0], nz = n.z + d[1];
                if (Math.abs(nx - sx) > range || Math.abs(nz - sz) > range) continue;
                boolean diag = d[0] != 0 && d[1] != 0;
                if (diag) {
                    // no corner cutting: both sides free at feet and head height
                    if (!g.free(n.x + d[0], n.y, n.z) || !g.free(n.x + d[0], n.y + 1, n.z) || !g.free(n.x, n.y, n.z + d[1]) || !g.free(n.x, n.y + 1, n.z + d[1])) continue;
                    if (stand(g, nx, n.y, nz)) step(open, cost, from, n, new Node(nx, n.y, nz), c + 1.414, tx, ty, tz, hasY);
                    continue;
                }
                if (stand(g, nx, n.y, nz)) {
                    step(open, cost, from, n, new Node(nx, n.y, nz), c + 1, tx, ty, tz, hasY);
                    continue;
                }
                // one up: a jump, with room over the head where one stands now
                if (g.free(n.x, n.y + 2, n.z) && stand(g, nx, n.y + 1, nz)) {
                    step(open, cost, from, n, new Node(nx, n.y + 1, nz), c + 2, tx, ty, tz, hasY);
                    continue;
                }
                // down: walk off the edge and fall up to three blocks
                if (!g.free(nx, n.y, nz) || !g.free(nx, n.y + 1, nz)) continue;
                for (int k = 1; k <= g.drop(); k++) {
                    if (!g.free(nx, n.y - k, nz)) break;
                    if (g.floor(nx, n.y - k - 1, nz) || g.climb(nx, n.y - k, nz)) {
                        step(open, cost, from, n, new Node(nx, n.y - k, nz), c + 1 + k * 0.5, tx, ty, tz, hasY);
                        break;
                    }
                }
            }
        }
        return null;
    }

    /** Whether some height of the column x z within range of y is a place to stand. */
    private static boolean column(Ground g, int x, int y, int z, int range) {
        for (int d = 0; d <= Math.min(range, 24); d++) {
            if (stand(g, x, y - d, z) || stand(g, x, y + d, z)) return true;
        }
        return false;
    }

    private static boolean goal(Node n, int tx, int ty, int tz, boolean hasY, boolean exact) {
        if (hasY && Math.abs(n.y - ty) > (exact ? 0 : 2)) return false;
        if (exact) return n.x == tx && n.z == tz;
        return Math.abs(n.x - tx) <= 1 && Math.abs(n.z - tz) <= 1;
    }

    private static double h(Node n, int tx, int ty, int tz, boolean hasY) {
        double dx = n.x - tx, dz = n.z - tz, dy = hasY ? n.y - ty : 0;
        return Math.sqrt(dx * dx + dz * dz + dy * dy);
    }

    private static void step(PriorityQueue<Open> open, Map<Node, Double> cost, Map<Node, Node> from, Node a, Node b, double c, int tx, int ty, int tz, boolean hasY) {
        Double was = cost.get(b);
        if (was != null && was <= c) return;
        cost.put(b, c);
        from.put(b, a);
        open.add(new Open(b, c + h(b, tx, ty, tz, hasY)));
    }

    private static List<int[]> back(Map<Node, Node> from, Node n, Node start) {
        List<int[]> out = new ArrayList<>();
        for (Node at = n; at != null && !at.equals(start); at = from.get(at)) out.add(new int[] {at.x, at.y, at.z});
        Collections.reverse(out);
        return out;
    }
}
