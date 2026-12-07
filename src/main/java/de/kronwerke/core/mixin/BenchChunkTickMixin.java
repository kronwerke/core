package de.kronwerke.core.mixin;

import de.kronwerke.core.bench.Bench;
import de.kronwerke.core.bench.BenchCounters;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Counts the chunks a dimension really ticks (random ticks, weather), for the recorder, and in
 * the one tick a second it gathers in, which ones. Which chunks tick is not only a matter of the
 * simulation distance: ServerCore ticks fewer under load.
 */
@Mixin(ServerLevel.class)
public abstract class BenchChunkTickMixin implements BenchCounters.Level {

    @Unique
    private int kronwerke$tickedChunks;

    @Unique
    private final LongOpenHashSet kronwerke$tickedNow = new LongOpenHashSet();

    @Inject(method = "tickChunk", at = @At("HEAD"), require = 0)
    private void kronwerke$countChunk(LevelChunk chunk, int randomTickSpeed, CallbackInfo ci) {
        if (!Bench.on) return;
        kronwerke$tickedChunks++;
        if (Bench.collect) kronwerke$tickedNow.add(chunk.getPos().toLong());
    }

    @Override
    public int kronwerke$takeTickedChunks() {
        int n = kronwerke$tickedChunks;
        kronwerke$tickedChunks = 0;
        return n;
    }

    @Override
    public LongOpenHashSet kronwerke$tickedNow() {
        return kronwerke$tickedNow;
    }
}
