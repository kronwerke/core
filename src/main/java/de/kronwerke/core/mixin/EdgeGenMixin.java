package de.kronwerke.core.mixin;

import java.util.concurrent.CompletableFuture;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import de.kronwerke.core.worldgen.WorldEdge;
import net.minecraft.server.level.GenerationChunkHolder;
import net.minecraft.util.StaticCache2D;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatusTasks;
import net.minecraft.world.level.chunk.status.ChunkStep;
import net.minecraft.world.level.chunk.status.WorldGenContext;

/**
 * Chunks outside the world's edge stay empty: every step that would put structures, ground,
 * caves, plants or animals into them is passed over. Biomes and light go on as usual, so the
 * chunk is a whole chunk of nothing.
 */
@Mixin(ChunkStatusTasks.class)
public abstract class EdgeGenMixin implements de.kronwerke.core.worldgen.EdgeHook {
    @Inject(method = {"generateStructureStarts", "generateNoise", "generateSurface", "generateCarvers", "generateFeatures", "generateSpawn"},
            at = @At("HEAD"), cancellable = true)
    private static void kronwerke$nothingBeyond(WorldGenContext context, ChunkStep step, StaticCache2D<GenerationChunkHolder> cache, ChunkAccess chunk,
            CallbackInfoReturnable<CompletableFuture<ChunkAccess>> cir) {
        if (WorldEdge.beyondChunk(context.level().dimension(), chunk.getPos().x, chunk.getPos().z)) cir.setReturnValue(CompletableFuture.completedFuture(chunk));
    }
}
