package de.kronwerke.core.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.kronwerke.core.players.PlayerLimits;
import net.minecraft.server.commands.ListPlayersCommand;
import net.minecraft.server.players.PlayerList;

/**
 * list names the shown maximum: the launcher hands its answer to the bot, and the bot's status
 * is what the website shows. The bot and the launcher parse vanilla's sentence, so only the
 * number changes.
 */
@Mixin(ListPlayersCommand.class)
public abstract class ListPlayersShownMixin {

    // the maximum is read inside the lambda that builds the message
    @WrapOperation(method = {"format", "lambda$format$3"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;getMaxPlayers()I"))
    private static int kronwerke$shown(PlayerList list, Operation<Integer> original) {
        return PlayerLimits.shown(original.call(list));
    }
}
