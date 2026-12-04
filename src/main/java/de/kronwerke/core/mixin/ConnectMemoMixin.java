package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.kronwerke.core.client.PackUpdate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.TransferState;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/** Remembers where the game is connecting to, so an update at the server's door can go on into it (client/PackUpdate). */
@Mixin(ConnectScreen.class)
public abstract class ConnectMemoMixin {
    @Inject(method = "startConnecting", at = @At("HEAD"), require = 0)
    private static void kronwerke$remember(Screen parent, Minecraft minecraft, ServerAddress address, ServerData data, boolean quickPlay, TransferState transfer, CallbackInfo ci) {
        PackUpdate.connecting(address, data);
    }
}
