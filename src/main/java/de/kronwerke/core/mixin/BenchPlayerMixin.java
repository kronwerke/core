package de.kronwerke.core.mixin;

import de.kronwerke.core.bench.BenchCounters;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** A counter of sent chunks on every player, so counting needs no lookup per chunk. */
@Mixin(ServerPlayer.class)
public abstract class BenchPlayerMixin implements BenchCounters.Player {

    @Unique
    private int kronwerke$chunksSent;

    @Override
    public void kronwerke$chunkSent() {
        kronwerke$chunksSent++;
    }

    @Override
    public int kronwerke$takeChunksSent() {
        int n = kronwerke$chunksSent;
        kronwerke$chunksSent = 0;
        return n;
    }
}
