package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.kronwerke.core.client.PauseSlide;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** The pause menu's way out takes a moment: the player's own close is held back for it (client/PauseSlide). */
@Mixin(Minecraft.class)
public abstract class PauseSlideMixin {
    @Inject(method = "setScreen", at = @At("HEAD"), cancellable = true)
    private void kronwerke$slideOut(Screen next, CallbackInfo ci) {
        if (PauseSlide.hold((Minecraft) (Object) this, next)) ci.cancel();
    }
}
