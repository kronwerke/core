package de.kronwerke.core.perf;

import de.kronwerke.core.config.KronwerkeConfig;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/**
 * Structure starts for checks on the server thread come only from chunks that are loaded.
 * A structure piece in a loaded chunk can point at a start chunk eight and more chunks away;
 * vanilla reads that chunk from disk on the spot and the whole server waits for it. Natural
 * spawning (structure mobs) and the location advancements of every player ask this all the
 * time, so players flying into new terrain froze the server for seconds in the load test.
 */
public final class StructureStarts {

    private StructureStarts() {
    }

    public static boolean enabled() {
        try {
            return KronwerkeConfig.STRUCTURE_STARTS_LOADED_ONLY.get();
        } catch (IllegalStateException e) {
            return false; // config not loaded yet
        }
    }

    /** True when this lookup may skip unloaded chunks: a running level on its own server thread, not world generation. */
    public static boolean applies(LevelAccessor level) {
        return level instanceof ServerLevel server && server.getServer().isSameThread() && enabled();
    }

    /** The chunk at that status if it is loaded that far, without loading or waiting; null otherwise. */
    public static ChunkAccess loaded(ServerLevel level, int x, int z, ChunkStatus status) {
        ChunkHolder holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(ChunkPos.asLong(x, z));
        return holder == null ? null : holder.getChunkIfPresent(status);
    }
}
