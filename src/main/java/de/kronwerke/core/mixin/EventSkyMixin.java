package de.kronwerke.core.mixin;

import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.kronwerke.core.client.event.Storm;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.LevelRenderer;

/** In the snowstorm of a train ride (client/event/Storm) no sky is drawn: no sun, no void below, only the fog's colour. */
@Mixin(LevelRenderer.class)
public abstract class EventSkyMixin {
    @Inject(method = "renderSky", at = @At("HEAD"), cancellable = true)
    private void kronwerke$storm(Matrix4f frustum, Matrix4f projection, float partialTick, Camera camera, boolean foggy, Runnable fogSetup, CallbackInfo ci) {
        if (Storm.on()) ci.cancel();
    }
}
