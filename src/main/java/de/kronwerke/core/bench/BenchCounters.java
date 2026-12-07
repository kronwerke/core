package de.kronwerke.core.bench;

/** Counters the recorder's mixins keep on vanilla objects. */
public final class BenchCounters {
    private BenchCounters() {
    }

    /** On every ServerLevel. */
    public interface Level {
        /** Chunks ticked since the last call. */
        int kronwerke$takeTickedChunks();

        /** The chunks ticked in the tick the recorder gathers in; it empties the set when done. */
        it.unimi.dsi.fastutil.longs.LongOpenHashSet kronwerke$tickedNow();
    }

    /** On every ServerPlayer. */
    public interface Player {
        void kronwerke$chunkSent();

        /** Chunks sent since the last call. */
        int kronwerke$takeChunksSent();
    }
}
