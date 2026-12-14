package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.kronwerke.core.client.VersionLabel;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.LoadingOverlay;

/** The version line on the loading screen (client/VersionLabel), fading out with it. */
@Mixin(LoadingOverlay.class)
public abstract class VersionLabelLoadingMixin {
    @Shadow
    private long fadeOutStart;

    @Inject(method = "render", at = @At("TAIL"))
    private void kronwerke$version(GuiGraphics g, int mouseX, int mouseY, float partial, CallbackInfo ci) {
        float out = fadeOutStart > -1L ? (Util.getMillis() - fadeOutStart) / 1000f : 0f;
        VersionLabel.drawLoading(g, out <= 0 ? 1f : Math.max(0f, 1f - out));
    }
}
