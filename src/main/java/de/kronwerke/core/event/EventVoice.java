package de.kronwerke.core.event;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import de.kronwerke.core.KronwerkeCore;

/**
 * Who hears whom in Simple Voice Chat while the hunt runs: everybody in a station's box or in a
 * train hears only their own group (a hidden, isolated group of the voice chat each), in the
 * lobby and the finale everybody talks as usual. The voice chat is optional: without it (or
 * with "voice": false in event.json) nothing of this does anything. The voice chat's own
 * classes are touched only in voice/EventVoicePlugin, which the voice chat loads itself.
 */
public final class EventVoice {
    /** What the voice chat does for the hunt; set by its plugin once the voice chat's server runs. */
    public interface Groups {
        /** Puts the player into the group of that key (made when needed), or out of the hunt's groups for null. */
        void put(UUID player, String key, String name);

        /** Groups nobody is meant to be in any more are removed. */
        void tidy(java.util.Set<String> used);

        void clear();
    }

    private static volatile Groups groups;
    private static final Map<UUID, String> current = new HashMap<>();
    /**
     * Who hears whom besides the groups: a speaker to the commentators who listen to them
     * (event/EventCast). Their microphone is passed on to the commentator alone, who is in no
     * group and whose own voice reaches nobody of it. Read by the voice chat's own thread.
     */
    private static volatile Map<UUID, java.util.List<UUID>> heard = Map.of();

    private EventVoice() {
    }

    public static void groups(Groups g) {
        groups = g;
        KronwerkeCore.LOGGER.info("event: the voice chat is there, groups for the boxes and the trains {}", g == null ? "off" : "on");
    }

    static boolean there() {
        return groups != null;
    }

    /** Where everybody is meant to talk now: player to group key, absent for the open air. */
    static void update(Map<UUID, String> wanted, java.util.function.Function<String, String> names) {
        Groups g = groups;
        if (g == null) return;
        try {
            for (var e : wanted.entrySet()) {
                if (e.getValue().equals(current.get(e.getKey()))) continue;
                g.put(e.getKey(), e.getValue(), names.apply(e.getValue()));
                current.put(e.getKey(), e.getValue());
            }
            for (UUID id : java.util.List.copyOf(current.keySet())) {
                if (wanted.containsKey(id)) continue;
                g.put(id, null, null);
                current.remove(id);
            }
            g.tidy(new java.util.HashSet<>(wanted.values()));
        } catch (RuntimeException | LinkageError e) {
            KronwerkeCore.LOGGER.warn("event: the voice chat's groups failed, left alone from now on: {}", e.toString());
            groups = null;
        }
    }

    /** The group a player talks in now (its key), or null for the open air. */
    public static String groupOf(UUID player) {
        return current.get(player);
    }

    /** Everybody in the group of that key. */
    static java.util.List<UUID> members(String key) {
        java.util.List<UUID> out = new java.util.ArrayList<>();
        for (var e : current.entrySet()) if (e.getValue().equals(key)) out.add(e.getKey());
        return out;
    }

    /** Who listens to whom from now on: speaker to the commentators who hear them. */
    static void listeners(Map<UUID, java.util.List<UUID>> map) {
        heard = Map.copyOf(map);
    }

    /** The commentators who hear this speaker, for the voice chat's plugin. */
    public static java.util.List<UUID> listenersOf(UUID speaker) {
        return heard.getOrDefault(speaker, java.util.List.of());
    }

    /** Somebody left: they are in no group of ours any more (the voice chat forgets them anyway). */
    static void forget(UUID id) {
        current.remove(id);
    }

    /** The evening ends: everybody out of the hunt's groups, the groups gone. */
    static void clear() {
        Groups g = groups;
        current.clear();
        heard = Map.of();
        if (g == null) return;
        try {
            g.clear();
        } catch (RuntimeException | LinkageError e) {
            KronwerkeCore.LOGGER.warn("event: the voice chat's groups could not be cleared: {}", e.toString());
        }
    }
}
