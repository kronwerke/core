package de.kronwerke.core.perf;

import de.kronwerke.core.config.KronwerkeConfig;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerPlayer;

/**
 * When a moving player looks again at which entities it sees. Vanilla does it for every
 * entity of the dimension on every movement packet, so 60 moving players with 5000 entities
 * around made 300 000 checks a tick. Crossing into another chunk section still checks at once
 * (ChunkMap.tick does the same for every section change); inside a section the check runs
 * every few ticks, spread over the players by their id. An entity at the edge of the range
 * shows up at most that many ticks later.
 */
public final class TrackerRefresh {

    private TrackerRefresh() {
    }

    public static int every() {
        try {
            return KronwerkeConfig.TRACKER_REFRESH_TICKS.get();
        } catch (IllegalStateException e) {
            return 0; // config not loaded yet: vanilla
        }
    }

    public static boolean due(ServerPlayer player) {
        int every = every();
        if (every <= 1) return true;
        if (player.getLastSectionPos().asLong() != SectionPos.of(player).asLong()) return true;
        return Math.floorMod(player.tickCount + player.getId(), every) == 0;
    }
}
