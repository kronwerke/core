package de.kronwerke.core.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityTickList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/**
 * The entity tick list keeps a spare copy of itself for changes made while the entities tick.
 * Vanilla leaves that copy filled when the tick is over, so entities removed afterwards (a
 * player who left, with everything a player holds) stay in memory until the next change made
 * during a tick. On a server without players that change never comes. The spare copy is emptied
 * once the tick is through with it; vanilla empties it anyway before it uses it again.
 */
@Mixin(EntityTickList.class)
public abstract class TickListSpareMixin {

    @Shadow
    private Int2ObjectMap<Entity> passive;
    @Shadow
    private Int2ObjectMap<Entity> iterated;

    @Inject(method = "forEach", at = @At("RETURN"))
    private void kronwerke$emptySpare(Consumer<Entity> action, CallbackInfo ci) {
        if (this.iterated == null && !this.passive.isEmpty()) this.passive.clear();
    }
}
