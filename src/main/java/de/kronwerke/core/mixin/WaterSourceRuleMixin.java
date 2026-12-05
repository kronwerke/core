package de.kronwerke.core.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import de.kronwerke.core.perf.FluidRules;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.material.WaterFluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The water source conversion rule from the held rule value, see FluidRules. */
@Mixin(WaterFluid.class)
public abstract class WaterSourceRuleMixin {

    @WrapOperation(method = "canConvertToSource(Lnet/minecraft/world/level/Level;)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"))
    private boolean kronwerke$heldRule(GameRules rules, GameRules.Key<GameRules.BooleanValue> key, Operation<Boolean> original) {
        return key == GameRules.RULE_WATER_SOURCE_CONVERSION ? FluidRules.water(rules) : original.call(rules, key);
    }
}
