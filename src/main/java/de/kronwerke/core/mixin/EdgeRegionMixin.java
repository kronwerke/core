package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import de.kronwerke.core.worldgen.WorldEdge;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What grows or is built in the last chunk of the world may not reach over the edge: a tree
 * at the rim loses the leaves that would hang outside, so the cut stays clean.
 */
@Mixin(WorldGenRegion.class)
public abstract class EdgeRegionMixin implements de.kronwerke.core.worldgen.EdgeHook {
    @Shadow
    @Final
    private ServerLevel level;

    @Inject(method = "setBlock", at = @At("HEAD"), cancellable = true)
    private void kronwerke$notBeyond(BlockPos pos, BlockState state, int flags, int recursionLeft, CallbackInfoReturnable<Boolean> cir) {
        if (WorldEdge.beyond(level.dimension(), pos.getX(), pos.getZ())) cir.setReturnValue(false);
    }
}
