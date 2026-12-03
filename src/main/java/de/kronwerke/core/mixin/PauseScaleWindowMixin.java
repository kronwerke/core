package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.mojang.blaze3d.platform.Window;

import de.kronwerke.core.client.PauseScale;

/** While the pause menu is up, every question for the interface's size is answered with the largest that fits (client/PauseScale). */
@Mixin(Window.class)
public abstract class PauseScaleWindowMixin {
    @ModifyVariable(method = "calculateScale", at = @At("HEAD"), argsOnly = true, index = 1)
    private int kronwerke$pauseKeepsItsSize(int option) {
        return PauseScale.keeps() ? 0 : option;
    }
}
