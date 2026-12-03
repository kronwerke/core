package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;

/** While the pause menu is open, a resized window keeps the menu at the largest size that fits (see client/PauseScale). */
@Mixin(Minecraft.class)
public abstract class PauseScaleMixin {
    @Shadow
    public Screen screen;

    @ModifyArg(method = "resizeDisplay", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/Window;calculateScale(IZ)I"), index = 0)
    private int kronwerke$pauseKeepsItsSize(int option) {
        return this.screen instanceof PauseScreen ? 0 : option;
    }
}
