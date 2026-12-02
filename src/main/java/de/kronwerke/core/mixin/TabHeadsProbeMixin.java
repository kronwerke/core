package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import de.kronwerke.core.camera.CameraClient;
import net.minecraft.client.gui.components.PlayerTabOverlay;

/**
 * The tab list draws the players' heads only on a server that checks accounts. The local test
 * servers do not, so a test client (-Dkronwerke.probe=true) draws them anyway and its pictures
 * show what players see on the real server. Without the switch nothing changes.
 */
@Mixin(PlayerTabOverlay.class)
public abstract class TabHeadsProbeMixin {

    @ModifyExpressionValue(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/network/Connection;isEncrypted()Z"))
    private boolean kronwerke$headsInTests(boolean encrypted) {
        return encrypted || CameraClient.PROBE;
    }
}
