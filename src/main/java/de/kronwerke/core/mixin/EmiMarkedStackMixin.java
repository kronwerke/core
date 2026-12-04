package de.kronwerke.core.mixin;

import de.kronwerke.core.compat.EmiLocks;
import dev.emi.emi.api.stack.EmiStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * EMI draws the items of its list in one batch, and a batch draws no item decorations: the
 * padlock of an item the player has not unlocked (LockedDecorator) was missing exactly where
 * a player looks things up. Such an item is drawn one by one, like EMI draws enchanted
 * items. Nothing without EMI, and nothing while no lock holds anything.
 */
@Pseudo
@Mixin(targets = "dev.emi.emi.api.stack.ItemEmiStack", remap = false)
public abstract class EmiMarkedStackMixin {

    @Inject(method = "isUnbatchable", at = @At("HEAD"), cancellable = true, require = 0)
    private void kronwerke$marked(CallbackInfoReturnable<Boolean> cir) {
        if (EmiLocks.marked(((EmiStack) (Object) this).getItemStack())) cir.setReturnValue(true);
    }
}
