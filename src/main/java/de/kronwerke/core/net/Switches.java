package de.kronwerke.core.net;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.config.KronwerkeConfig;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Switches a server holds for its players' games (asked by Samuel on 03.12.2026: as much as
 * possible is to be set on the server, so that an emergency needs a server setting and not a
 * new pack on every computer).
 *
 * Each name stands for something Core draws or does on the client. A server lists the names
 * to leave off (config client.off, or kronwerke/overrides.properties), tells every player
 * who joins and everybody again when the list changes. A client that was told nothing has
 * everything on. Turning a thing off never takes a rule away: without the edge's picture the
 * world still ends there, without the tab list's drawing the game's own list shows.
 */
public final class Switches {
    /** The picture of the nothing behind the world's edge. */
    public static final String EDGE_PICTURE = "edge.picture";
    /** What walking into the nothing does to the picture (camera, field of view, colours, flash). */
    public static final String EDGE_TRIP = "edge.trip";
    /** The winter's snowfall. */
    public static final String WINTER = "winter";
    /** Core's drawing of the tab list. */
    public static final String TAB = "tab";
    /** Core's drawing of the goal's bar. */
    public static final String GOAL_BAR = "goalbar";
    /** The obelisk's sky, beams and screen effects. */
    public static final String OBELISK = "obelisk.effects";
    /** The hints over locked machines and blocks. */
    public static final String LOCK_HINTS = "lockhints";
    /** The pictures drawn while the game's thread is busy loading. */
    public static final String LOAD_PICTURES = "loadpictures";
    /** The pause menu's fixed size. */
    public static final String PAUSE_SIZE = "pausesize";
    /** The pause menu sliding in and out. */
    public static final String PAUSE_SLIDE = "pauseslide";

    /** The followed quest of a villager on the screen's edge (the journal still shows it). */
    public static final String QUEST_TRACKER = "questtracker";

    public static final List<String> ALL = List.of(EDGE_PICTURE, EDGE_TRIP, WINTER, TAB, GOAL_BAR, OBELISK, LOCK_HINTS, LOAD_PICTURES, PAUSE_SIZE, PAUSE_SLIDE, QUEST_TRACKER);

    private static volatile Set<String> off = Set.of();
    private static String sent = "";

    private Switches() {
    }

    /** On a client: whether the server leaves this on. */
    public static boolean on(String name) {
        return !off.contains(name);
    }

    /** On a client: the server's word; empty when it said nothing or the player left. */
    public static void told(String list) {
        off = parse(list, false);
    }

    private static Set<String> parse(String list, boolean complain) {
        Set<String> names = new LinkedHashSet<>();
        if (list != null) {
            for (String part : list.split(",")) {
                String n = part.strip();
                if (n.isEmpty()) continue;
                if (ALL.contains(n)) names.add(n);
                else if (complain) KronwerkeCore.LOGGER.warn("client.off names \"{}\", which is no switch. The switches are: {}", n, String.join(", ", ALL));
            }
        }
        return Set.copyOf(names);
    }

    private static String text() {
        try {
            return String.join(",", parse(KronwerkeConfig.CLIENT_OFF.get(), true));
        } catch (IllegalStateException e) {
            return "";      // asked before the config is there
        }
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            String now = text();
            if (!now.equals(sent)) said(now);
            PacketDistributor.sendToPlayer(p, new KwNetwork.SwitchesPayload(now));
        });
    }

    /** The config was read again: everybody who is on hears what changed. */
    public static void reloaded() {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        // the file's watcher has a thread of its own
        server.execute(() -> {
            String now = text();
            if (now.equals(sent)) return;
            said(now);
            PacketDistributor.sendToAllPlayers(new KwNetwork.SwitchesPayload(now));
        });
    }

    private static void said(String now) {
        sent = now;
        KronwerkeCore.LOGGER.info(now.isEmpty() ? "The players' games are told to leave nothing off" : "The players' games are told to leave off: {}", now);
    }
}
