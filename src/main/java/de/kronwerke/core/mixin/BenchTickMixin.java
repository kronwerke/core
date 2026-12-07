package de.kronwerke.core.mixin;

import de.kronwerke.core.bench.Bench;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

/**
 * Times the whole tick for the recorder. Vanilla's own figure stops before the end-of-tick
 * event, so the mods' work there would be missing from it.
 */
@Mixin(MinecraftServer.class)
public abstract class BenchTickMixin {

    @Inject(method = "tickServer", at = @At("HEAD"))
    private void kronwerke$benchBegin(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        if (Bench.on) Bench.tickBegin();
    }

    @Inject(method = "tickServer", at = @At("RETURN"))
    private void kronwerke$benchEnd(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        if (Bench.on) Bench.tickEnd();
    }
}
