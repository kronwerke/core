package de.kronwerke.core.mixin;

import de.kronwerke.core.bench.Bench;
import de.kronwerke.core.bench.BenchCounters;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.PlayerChunkSender;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Counts the chunks really sent to each player (not those only queued), for the recorder. */
@Mixin(PlayerChunkSender.class)
public abstract class BenchChunkSendMixin {

    @Inject(method = "sendChunk", at = @At("HEAD"), require = 0)
    private static void kronwerke$countSend(ServerGamePacketListenerImpl listener, ServerLevel level, LevelChunk chunk, CallbackInfo ci) {
        if (Bench.on && listener.player instanceof BenchCounters.Player p) p.kronwerke$chunkSent();
    }
}
