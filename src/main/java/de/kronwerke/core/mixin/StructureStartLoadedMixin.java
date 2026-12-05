package de.kronwerke.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.kronwerke.core.perf.StructureStarts;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.chunk.StructureAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Structure starts from loaded chunks only, see StructureStarts. */
@Mixin(StructureManager.class)
public abstract class StructureStartLoadedMixin {

    @WrapOperation(method = "fillStartsForStructure", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/LevelAccessor;getChunk(IILnet/minecraft/world/level/chunk/status/ChunkStatus;)Lnet/minecraft/world/level/chunk/ChunkAccess;"))
    private ChunkAccess kronwerke$loadedStartChunk(LevelAccessor level, int x, int z, ChunkStatus status, Operation<ChunkAccess> original) {
        if (StructureStarts.applies(level)) return StructureStarts.loaded((ServerLevel) level, x, z, status);
        return original.call(level, x, z, status);
    }

    // a start chunk that is not loaded holds no start for now
    @Inject(method = "getStartForStructure", at = @At("HEAD"), cancellable = true)
    private void kronwerke$noChunkNoStart(SectionPos pos, Structure structure, StructureAccess access, CallbackInfoReturnable<StructureStart> cir) {
        if (access == null) cir.setReturnValue(null);
    }
}
