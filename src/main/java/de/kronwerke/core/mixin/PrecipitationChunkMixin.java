package de.kronwerke.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.kronwerke.core.perf.PrecipitationChunk;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The precipitation of a chunk tick reads heights from the chunk being ticked, see PrecipitationChunk. */
@Mixin(ServerLevel.class)
public abstract class PrecipitationChunkMixin {

    @Inject(method = "tickChunk", at = @At("HEAD"))
    private void kronwerke$enterChunk(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        PrecipitationChunk.enter(chunk);
    }

    @Inject(method = "tickChunk", at = @At("RETURN"))
    private void kronwerke$leaveChunk(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        PrecipitationChunk.leave();
    }

    @WrapOperation(method = "tickPrecipitation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getHeightmapPos(Lnet/minecraft/world/level/levelgen/Heightmap$Types;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/BlockPos;"))
    private BlockPos kronwerke$heightFromChunk(ServerLevel level, Heightmap.Types type, BlockPos pos, Operation<BlockPos> original) {
        BlockPos at = PrecipitationChunk.height(type, pos);
        return at != null ? at : original.call(level, type, pos);
    }
}
