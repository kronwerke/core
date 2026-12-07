package de.kronwerke.core.mixin;

import de.kronwerke.core.perf.WorldEditGate;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** WorldEdit only on the servers that need it, see WorldEditGate. */
@Pseudo
@Mixin(targets = "com.sk89q.worldedit.neoforge.NeoForgeWorldEdit", remap = false)
public abstract class WorldEditGateMixin {

    @Inject(method = "serverStarted", at = @At("HEAD"), cancellable = true, require = 0)
    private void kronwerke$notHere(ServerStartedEvent event, CallbackInfo ci) {
        if (WorldEditGate.off()) ci.cancel();
    }

    @Inject(method = "registerCommands", at = @At("HEAD"), cancellable = true, require = 0)
    private void kronwerke$noCommands(RegisterCommandsEvent event, CallbackInfo ci) {
        if (WorldEditGate.off()) ci.cancel();
    }
}
