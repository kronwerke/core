package de.kronwerke.core.mixin;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import de.kronwerke.core.worldgen.WorldEdge;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Chunks outside the world's edge are neither read from the world's files nor written to
 * them. What lies out there on the disk (ground generated before the edge was set, the
 * half made neighbours of the last chunks) is never shown: the chunk is made anew, empty,
 * every time. And the empty chunk never replaces what the disk has, so an edge that is moved
 * outwards later finds the world as it was generated, not holes.
 */
@Mixin(ChunkMap.class)
public abstract class EdgeStoreMixin implements de.kronwerke.core.worldgen.EdgeHook {
    @Shadow
    @Final
    ServerLevel level;

    @Inject(method = "readChunk", at = @At("HEAD"), cancellable = true)
    private void kronwerke$nothingStored(ChunkPos pos, CallbackInfoReturnable<CompletableFuture<Optional<CompoundTag>>> cir) {
        if (WorldEdge.beyondChunk(level.dimension(), pos.x, pos.z)) cir.setReturnValue(CompletableFuture.completedFuture(Optional.empty()));
    }

    @Inject(method = "save", at = @At("HEAD"), cancellable = true)
    private void kronwerke$nothingKept(ChunkAccess chunk, CallbackInfoReturnable<Boolean> cir) {
        if (WorldEdge.beyondChunk(level.dimension(), chunk.getPos().x, chunk.getPos().z)) {
            chunk.setUnsaved(false);
            cir.setReturnValue(false);
        }
    }
}
