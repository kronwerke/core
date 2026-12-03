package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import de.kronwerke.core.compat.StalkerQuiet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/** Born in Chaos keeps its "something is chasing you" and the roar that goes with it to itself; see {@link StalkerQuiet}. */
@Pseudo
@Mixin(targets = "net.mcreator.borninchaosv.procedures.BadFeelingactivationProcedure", remap = false)
public abstract class StalkerQuietMixin {
    @Redirect(method = "execute", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;displayClientMessage(Lnet/minecraft/network/chat/Component;Z)V"), require = 0)
    private static void kronwerke$say(Player player, Component message, boolean bar) {
        if (!StalkerQuiet.warning(message)) player.displayClientMessage(message, bar);
    }

    @Redirect(method = "execute", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"), require = 0)
    private static void kronwerke$sound(Level level, Player player, BlockPos at, SoundEvent sound, SoundSource source, float volume, float pitch) {
        if (!StalkerQuiet.roar(sound)) level.playSound(player, at, sound, source, volume, pitch);
    }

    @Redirect(method = "execute", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;playLocalSound(DDDLnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FFZ)V"), require = 0)
    private static void kronwerke$localSound(Level level, double x, double y, double z, SoundEvent sound, SoundSource source, float volume, float pitch, boolean delayed) {
        if (!StalkerQuiet.roar(sound)) level.playLocalSound(x, y, z, sound, source, volume, pitch, delayed);
    }
}
