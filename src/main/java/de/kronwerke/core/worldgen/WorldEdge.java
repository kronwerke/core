package de.kronwerke.core.worldgen;

import de.kronwerke.core.KronwerkeCore;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Where the world ends.
 *
 * Inside the box the world is as it is. Outside there is not one block: the chunks out there
 * are made empty, and nothing that is built at the rim may reach across. So the world stops
 * from one block to the next, with its inside cut open, and what lies beyond is drawn by the
 * client (client/EdgeFx).
 *
 * The box is in blocks, lies on chunk borders, and holds for the overworld. The server has it
 * from its config (world.edge, "minX,minZ,maxX,maxZ"; -Dkronwerke.edge wins, for test set-ups)
 * and tells every client that joins (edge/EdgeWatch), so nothing about it is installed on a
 * player's side.
 */
public final class WorldEdge {
    /** minX and minZ are the first blocks of the world, maxX and maxZ the first that are not. */
    public record Box(int minX, int minZ, int maxX, int maxZ) {
        public boolean holds(double x, double z) {
            return x >= minX && x < maxX && z >= minZ && z < maxZ;
        }

        /** How far outside a place lies, in blocks; 0 inside. */
        public double over(double x, double z) {
            double dx = x < minX ? minX - x : (x > maxX ? x - maxX : 0), dz = z < minZ ? minZ - z : (z > maxZ ? z - maxZ : 0);
            return Math.sqrt(dx * dx + dz * dz);
        }

        public String text() {
            return minX + "," + minZ + "," + maxX + "," + maxZ;
        }
    }

    private static final String FORCED = System.getProperty("kronwerke.edge");
    /** The server's box, read when a server starts and when its config changes: generation asks for every block. */
    private static volatile Box box = read(FORCED);
    /** What the server said, on a client. */
    private static volatile Box told;

    private WorldEdge() {
    }

    private static Box read(String text) {
        if (text == null || text.isBlank()) return null;
        try {
            String[] p = text.split(",");
            int x0 = Integer.parseInt(p[0].trim()), z0 = Integer.parseInt(p[1].trim()), x1 = Integer.parseInt(p[2].trim()), z1 = Integer.parseInt(p[3].trim());
            // onto chunk borders, so a chunk is either of the world or not
            Box box = new Box(Math.floorDiv(x0, 16) * 16, Math.floorDiv(z0, 16) * 16, Math.floorDiv(x1, 16) * 16, Math.floorDiv(z1, 16) * 16);
            if (box.maxX <= box.minX || box.maxZ <= box.minZ) throw new IllegalArgumentException("the box is empty");
            return box;
        } catch (RuntimeException e) {
            KronwerkeCore.LOGGER.warn("kronwerke.edge is not minX,minZ,maxX,maxZ: {}", text, e);
            return null;
        }
    }

    /** The server's box as text, empty without one; this is what a client is told. */
    public static String text() {
        if (FORCED != null && !FORCED.isBlank()) return FORCED;
        try {
            return de.kronwerke.core.config.KronwerkeConfig.WORLD_EDGE.get();
        } catch (IllegalStateException e) {
            return "";      // asked before the config is there
        }
    }

    /** Reads the server's box again. */
    public static void refresh() {
        box = read(text());
        if (box != null) check();
    }

    /** With an edge set, everything it is built into has to be in place. */
    private static void check() {
        for (Class<?> c : new Class<?>[] {net.minecraft.world.level.chunk.status.ChunkStatusTasks.class, net.minecraft.server.level.WorldGenRegion.class,
                net.minecraft.server.level.ChunkMap.class}) {
            if (!EdgeHook.class.isAssignableFrom(c)) {
                KronwerkeCore.LOGGER.error("The world has an edge ({}), but {} could not be changed for it: out there chunks are made, read or kept as anywhere. Another mod stands in the way; the edge must not go live like this.",
                        box.text(), c.getSimpleName());
            }
        }
    }

    /** The edge of this dimension as the server has it, or null where the world has none. */
    public static Box of(ResourceKey<Level> dimension) {
        return dimension == Level.OVERWORLD ? box : null;
    }

    /** On a client: the edge the server told about. */
    public static Box seen(ResourceKey<Level> dimension) {
        return dimension == Level.OVERWORLD ? told : null;
    }

    /** On a client: the server's word, or nothing when it has no edge or the player left. */
    public static void told(String text) {
        told = read(text);
    }

    /** True for a block that lies outside the world. */
    public static boolean beyond(ResourceKey<Level> dimension, int x, int z) {
        Box box = of(dimension);
        return box != null && !box.holds(x, z);
    }

    /** True for a chunk that lies outside the world. */
    public static boolean beyondChunk(ResourceKey<Level> dimension, int chunkX, int chunkZ) {
        return beyond(dimension, chunkX << 4, chunkZ << 4);
    }
}
