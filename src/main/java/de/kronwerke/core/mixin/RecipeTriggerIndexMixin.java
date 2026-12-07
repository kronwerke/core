package de.kronwerke.core.mixin;

import de.kronwerke.core.perf.RecipeTriggers;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.advancements.critereon.RecipeUnlockedTrigger;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.PlayerAdvancements;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps the recipe unlocked listeners by recipe as well, see RecipeTriggers. */
@Mixin(SimpleCriterionTrigger.class)
public abstract class RecipeTriggerIndexMixin {

    @Inject(method = "addPlayerListener", at = @At("TAIL"))
    private void kronwerke$indexAdd(PlayerAdvancements player, CriterionTrigger.Listener<?> listener, CallbackInfo ci) {
        if ((Object) this instanceof RecipeUnlockedTrigger) RecipeTriggers.add(player, listener);
    }

    @Inject(method = "removePlayerListener", at = @At("TAIL"))
    private void kronwerke$indexRemove(PlayerAdvancements player, CriterionTrigger.Listener<?> listener, CallbackInfo ci) {
        if ((Object) this instanceof RecipeUnlockedTrigger) RecipeTriggers.remove(player, listener);
    }

    @Inject(method = "removePlayerListeners", at = @At("TAIL"))
    private void kronwerke$indexClear(PlayerAdvancements player, CallbackInfo ci) {
        if ((Object) this instanceof RecipeUnlockedTrigger) RecipeTriggers.removeAll(player);
    }
}
