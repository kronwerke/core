package de.kronwerke.core.perf;

import de.kronwerke.core.config.KronwerkeConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Snow, ice and filling cauldrons in the rain (tickPrecipitation) look up the height of a random
 * column of the chunk being ticked through the chunk cache, which costs a hash lookup and a
 * ticket check each time. The chunk being ticked is at hand, so the height is read from it.
 */
public final class PrecipitationChunk {
    private static LevelChunk current;

    private PrecipitationChunk() {
    }

    public static void enter(LevelChunk chunk) {
        current = on() ? chunk : null;
    }

    public static void leave() {
        current = null;
    }

    private static boolean on() {
        try {
            return KronwerkeConfig.PRECIPITATION_CHUNK.get();
        } catch (IllegalStateException e) {
            return false;
        }
    }

    /** The height from the chunk being ticked, or null when the position is not in it. */
    public static BlockPos height(Heightmap.Types type, BlockPos pos) {
        LevelChunk chunk = current;
        if (chunk == null || chunk.getPos().x != (pos.getX() >> 4) || chunk.getPos().z != (pos.getZ() >> 4)) return null;
        return new BlockPos(pos.getX(), chunk.getHeight(type, pos.getX() & 15, pos.getZ() & 15) + 1, pos.getZ());
    }
}
