package de.kronwerke.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.kronwerke.core.perf.WorldgenSkips;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Blender.of asks whether chunks of an older game version are near. To answer, the chunk
 * storage reads every chunk of each region file once (cached for 1024 regions), on the disk
 * thread, while the single world generation queue waits: a fifth of that queue's time after a
 * start. A world generated new with this version has no such chunks, and then the answer is
 * always no, which gives the same terrain.
 */
@Mixin(Blender.class)
public abstract class BlendingScanMixin {

    @WrapOperation(method = "of", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/WorldGenRegion;isOldChunkAround(Lnet/minecraft/world/level/ChunkPos;I)Z"))
    private static boolean kronwerke$noOldChunks(WorldGenRegion region, ChunkPos pos, int radius, Operation<Boolean> original) {
        if (WorldgenSkips.skipBlendingScan()) return false;
        return original.call(region, pos, radius);
    }
}
