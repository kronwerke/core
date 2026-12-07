package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import de.kronwerke.core.players.PlayerLimits;
import net.minecraft.server.players.PlayerList;

/**
 * players.limit takes the place of server.properties' max-players: the login check reads the
 * field itself, everything else asks getMaxPlayers. Read on every call, so a config reload or
 * an override applies without a restart.
 */
@Mixin(PlayerList.class)
public abstract class PlayerListLimitMixin {

    @Shadow
    @Final
    protected int maxPlayers;

    @ModifyExpressionValue(method = "canPlayerLogin", at = @At(value = "FIELD", target = "Lnet/minecraft/server/players/PlayerList;maxPlayers:I"))
    private int kronwerke$admitted(int maxPlayersProperty) {
        return PlayerLimits.admitted(maxPlayersProperty);
    }

    @Inject(method = "getMaxPlayers", at = @At("HEAD"), cancellable = true)
    private void kronwerke$admittedMax(CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(PlayerLimits.admitted(this.maxPlayers));
    }
}
