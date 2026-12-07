package de.kronwerke.core.village.logic;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Who fought a boss: every player who hurt it, and when last. A boss falls to a group, and a
 * kill task counts for everybody who took part, not only for whoever struck the last blow.
 * Times are the game's ticks; a player who stopped fighting longer ago than the memory does
 * not count.
 */
public final class Fighters {
    /** A minute: long enough for a player who died and ran back from the bed, short enough that a passer-by who hit it once and went on does not count. */
    public static final long MEMORY = 20 * 60;

    private final Map<UUID, Map<UUID, Long>> hits = new HashMap<>();

    /** A player hurt the boss. */
    public void hurt(UUID boss, UUID player, long now) {
        hits.computeIfAbsent(boss, b -> new HashMap<>()).put(player, now);
    }

    /** The boss died: who fought it lately, and the boss is forgotten. */
    public List<UUID> died(UUID boss, long now) {
        Map<UUID, Long> who = hits.remove(boss);
        List<UUID> out = new ArrayList<>();
        if (who != null) for (Map.Entry<UUID, Long> e : who.entrySet()) if (now - e.getValue() <= MEMORY) out.add(e.getKey());
        return out;
    }

    /** Bosses nobody hurt for longer than the memory are forgotten (one that left the world, one that was unloaded). */
    public void forgetOld(long now) {
        hits.values().removeIf(who -> {
            who.values().removeIf(t -> now - t > MEMORY);
            return who.isEmpty();
        });
    }

    public int size() {
        return hits.size();
    }
}
