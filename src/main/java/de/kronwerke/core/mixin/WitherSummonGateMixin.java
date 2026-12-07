package de.kronwerke.core.mixin;

import de.kronwerke.core.boss.BossGate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.WitherSkullBlock;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The wither's pattern is found: before the skulls and the soul sand are cleared, the boss
 * gate may say it has to wait (boss/BossGate). The player's last skull and the dispenser's
 * both come here.
 */
@Mixin(WitherSkullBlock.class)
public abstract class WitherSummonGateMixin {
    @Inject(method = "checkSpawn(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/SkullBlockEntity;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/EntityType;create(Lnet/minecraft/world/level/Level;)Lnet/minecraft/world/entity/Entity;"),
            cancellable = true, require = 1)
    private static void kronwerke$waitForStage(Level level, BlockPos pos, SkullBlockEntity skull, CallbackInfo ci) {
        if (BossGate.refuse(level, pos, EntityType.WITHER)) ci.cancel();
    }
}
