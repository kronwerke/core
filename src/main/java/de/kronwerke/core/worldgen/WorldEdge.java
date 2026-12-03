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
 * The box is in blocks, lies on chunk borders, and holds for the overworld. For now it comes
 * from -Dkronwerke.edge=minX,minZ,maxX,maxZ on both sides.
 */
public final class WorldEdge {
    /** minX and minZ are the first blocks of the world, maxX and maxZ the first that are not. */
    public record Box(int minX, int minZ, int maxX, int maxZ) {
        public boolean holds(double x, double z) {
            return x >= minX && x < maxX && z >= minZ && z < maxZ;
        }
    }

    private static final Box BOX = read(System.getProperty("kronwerke.edge"));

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

    /** The edge of this dimension, or null where the world has none. */
    public static Box of(ResourceKey<Level> dimension) {
        return dimension == Level.OVERWORLD ? BOX : null;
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
