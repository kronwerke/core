package de.kronwerke.core.mixin;

import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import de.kronwerke.core.compat.SoulElytra;

/** Elytra Slot reads the Soul Elytra's cooldown where Deeper and Darker no longer keeps it; see {@link SoulElytra}. */
@Pseudo
@Mixin(targets = {"com.illusivesoulworks.elytraslot.common.integration.deeperdarker.SoulElytraBoostPayload",
        "com.illusivesoulworks.elytraslot.common.integration.deeperdarker.DeeperDarkerPlugin"}, remap = false)
public abstract class SoulElytraCooldownMixin {
    @Redirect(method = {"lambda$handle$0", "tick"}, at = @At(value = "FIELD", target = "Lcom/kyanite/deeperdarker/DeeperDarkerConfig;soulElytraCooldown:I", opcode = Opcodes.GETSTATIC), require = 0)
    private static int kronwerke$cooldown() {
        return SoulElytra.cooldown();
    }
}
