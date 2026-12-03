package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import de.kronwerke.core.client.WinterFx;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;

/** In the winter the client draws rain as snow (client/WinterFx); asked on the drawing thread only. */
@Mixin(Biome.class)
public abstract class WinterBiomeMixin {
    @Inject(method = "getPrecipitationAt", at = @At("RETURN"), cancellable = true)
    private void kronwerke$winter(BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> cir) {
        if (cir.getReturnValue() == Biome.Precipitation.RAIN && WinterFx.snows((Biome) (Object) this)) cir.setReturnValue(Biome.Precipitation.SNOW);
    }
}
