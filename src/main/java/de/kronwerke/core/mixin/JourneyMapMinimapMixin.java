package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.kronwerke.core.client.village.ClientHunt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/**
 * No minimap during the winter hunt: it lies over the hunt's own corner of the screen, and it
 * would show the stations from above (an invisible bridge, the partner's side).
 */
@Pseudo
@Mixin(targets = "journeymap.client.ui.minimap.MiniMap", remap = false)
public abstract class JourneyMapMinimapMixin {

    @Inject(method = "drawMap(Lnet/minecraft/client/gui/GuiGraphics;Z)V", at = @At("HEAD"), cancellable = true, require = 0)
    private void kronwerke$notInTheHunt(GuiGraphics g, boolean preview, CallbackInfo ci) {
        // it also draws itself behind every open screen, as a preview; only its own settings keep theirs
        Screen s = Minecraft.getInstance().screen;
        if (ClientHunt.active() && (s == null || !s.getClass().getName().startsWith("journeymap."))) ci.cancel();
    }
}
