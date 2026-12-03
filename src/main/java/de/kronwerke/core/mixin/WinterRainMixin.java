package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import de.kronwerke.core.client.WinterFx;
import net.minecraft.world.level.Level;

/** In the winter zone around the spawn the client's picture always has snowfall (client/WinterFx). */
@Mixin(Level.class)
public abstract class WinterRainMixin {
    @Inject(method = "getRainLevel", at = @At("RETURN"), cancellable = true)
    private void kronwerke$winter(float delta, CallbackInfoReturnable<Float> cir) {
        Level self = (Level) (Object) this;
        if (!self.isClientSide) return;
        float real = cir.getReturnValueF(), drawn = WinterFx.rain(self, real);
        if (drawn != real) cir.setReturnValue(drawn);
    }
}
