package de.kronwerke.core.mixin;

import de.kronwerke.core.perf.RecipeTriggers;
import net.minecraft.advancements.critereon.RecipeUnlockedTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The recipe unlocked trigger looks only at the listeners of that recipe, see RecipeTriggers. */
@Mixin(RecipeUnlockedTrigger.class)
public abstract class RecipeUnlockedFastMixin {

    @Inject(method = "trigger", at = @At("HEAD"), cancellable = true)
    private void kronwerke$byRecipe(ServerPlayer player, RecipeHolder<?> recipe, CallbackInfo ci) {
        if (!RecipeTriggers.on()) return;
        RecipeTriggers.trigger(player, recipe);
        ci.cancel();
    }
}
