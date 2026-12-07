package de.kronwerke.core.mixin;

import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** What the recorder reads from a dimension's chunk map. */
@Mixin(ChunkMap.class)
public interface BenchChunkMapAccessor {
    @Invoker("getChunks")
    Iterable<ChunkHolder> kronwerke$chunks();

    // ServerCore lowers it under load, so the player list's value is not what applies
    @Accessor("serverViewDistance")
    int kronwerke$viewDistance();
}
