package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import de.kronwerke.core.client.PauseSlide;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;

/** While the pause menu slides, the blur behind it grows and goes with it (client/PauseSlide). */
@Mixin(GameRenderer.class)
public abstract class PauseSlideBlurMixin {
    @ModifyExpressionValue(method = "processBlurEffect", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/Options;getMenuBackgroundBlurriness()I"))
    private int kronwerke$blurWithTheMenu(int blur) {
        float shown = PauseSlide.shown(Minecraft.getInstance().screen);
        return shown >= 1f ? blur : Math.round(blur * shown);
    }
}
