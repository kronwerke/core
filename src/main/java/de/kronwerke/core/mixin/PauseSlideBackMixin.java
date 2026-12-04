package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.kronwerke.core.client.PauseSlide;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

/** While the pause menu slides, the darkening behind it is drawn where it always is, and as strong as the menu is near (client/PauseSlide). */
@Mixin(Screen.class)
public abstract class PauseSlideBackMixin {
    @WrapOperation(method = "render", require = 0,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;renderBackground(Lnet/minecraft/client/gui/GuiGraphics;IIF)V"))
    private void kronwerke$backStays(Screen screen, GuiGraphics gui, int mouseX, int mouseY, float partial, Operation<Void> original) {
        float[] by = PauseSlide.by(screen);
        if (by == null) {
            original.call(screen, gui, mouseX, mouseY, partial);
            return;
        }
        gui.pose().pushPose();
        gui.pose().translate(-by[0], -by[1], 0f);
        gui.setColor(1f, 1f, 1f, PauseSlide.shown(screen));
        try {
            original.call(screen, gui, mouseX, mouseY, partial);
        } finally {
            gui.setColor(1f, 1f, 1f, 1f);
            gui.pose().popPose();
        }
    }
}
