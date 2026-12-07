package de.kronwerke.core.bench;

import java.util.ArrayList;
import java.util.List;

/**
 * One second of the recorder, gathered on the server thread and written as one line by the
 * writer thread. Plain fields: building the line is left to the writer.
 */
final class Sample {
    long epochMs;
    double seconds;      // since the recording started
    int tick;            // the server's tick counter at the end of the window
    long windowNanos;    // how long the window really was (a long tick stretches it)
    long[] ticks;        // nanoseconds of every tick that ended in the window
    long selfNanos;      // what gathering this sample cost the server thread
    final long[] parts = new long[4]; // of that: memory and clocks, chunks, entities, players
    long serverCpuNanos = -1, processCpuNanos = -1;
    long heapUsed, heapCommitted, heapMax, liveAfterGc = -1;
    final List<Gc> gcs = new ArrayList<>();
    final List<Dim> dims = new ArrayList<>();
    final List<Player> players = new ArrayList<>();

    record Gc(String name, String action, String cause, double ms, boolean pause, long after) {
    }

    static final class Dim {
        String id;
        int view, sim, randomTickSpeed;
        int holders, full, ticking, blockTicking, randomSections, tickedChunks, tickedNow, spawnChunks;
        int blockEntities;
        int entities, entitiesTicking;
        int players, hostile, passive, items, xp, other;
    }

    static final class Player {
        String id, dim;
        boolean bot, spectator, changedDim;
        int x, y, z, ping = -1;
        double speed = -1;
        int sim, simExcl, ticked, tickedExcl, view, viewExcl, near;
        double simShare, tickedShare, viewShare, mobsShare;
        int hostile, passive, mobsExcl;
        int sent;
        long bytes = -1;
    }
}
