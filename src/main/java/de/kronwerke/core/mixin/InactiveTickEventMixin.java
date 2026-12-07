package de.kronwerke.core.mixin;

import com.llamalad7.mixinextras.injector.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.kronwerke.core.perf.InactiveEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** NeoForge's entity tick events only on the ticks a mob really ticks, see InactiveEvents. */
@Mixin(ServerLevel.class)
public abstract class InactiveTickEventMixin {

    @WrapOperation(method = "tickNonPassenger", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/event/EventHooks;fireEntityTickPre(Lnet/minecraft/world/entity/Entity;)Lnet/neoforged/neoforge/event/tick/EntityTickEvent$Pre;"))
    private EntityTickEvent.Pre kronwerke$preWhenTicking(Entity entity, Operation<EntityTickEvent.Pre> original) {
        if (InactiveEvents.skipPre(entity, ((ServerLevel) (Object) this).getServer().getTickCount())) return new EntityTickEvent.Pre(entity);
        return original.call(entity);
    }

    @WrapWithCondition(method = "tickNonPassenger", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/event/EventHooks;fireEntityTickPost(Lnet/minecraft/world/entity/Entity;)V"))
    private boolean kronwerke$postWhenTicking(Entity entity) {
        return !InactiveEvents.skipPost(entity);
    }
}
