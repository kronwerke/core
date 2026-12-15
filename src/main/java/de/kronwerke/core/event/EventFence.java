package de.kronwerke.core.event;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import de.kronwerke.core.Text;
import de.kronwerke.core.event.logic.EventData;
import de.kronwerke.core.event.logic.EventData.Pos;
import de.kronwerke.core.event.logic.Hunt;
import de.kronwerke.core.event.logic.Hunt.Runner;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Where the players may walk. Until the finale the lobby is its hall and its platforms
 * (area in lobby.json): the square below with the treasure, the market and the forest open
 * with the finale. At a station it is the station's own area (area in its file, from its
 * origin), so nobody climbs around a puzzle over the hills or ends in a ditch without a way
 * back. Whoever steps over the line stands again where they last stood inside it, with a line
 * that says why. Nobody in creative or spectator is held, nor anybody outside the hunt.
 */
final class EventFence {
    private record Stand(String place, Vec3 at) {
    }

    private static final Map<UUID, Stand> last = new HashMap<>();
    /** How often a player was put back since the start (the test run asks). */
    private static final Map<UUID, Integer> held = new HashMap<>();

    private EventFence() {
    }

    static void clear() {
        last.clear();
        held.clear();
    }

    static int held(UUID id) {
        return held.getOrDefault(id, 0);
    }

    /** Four times a second. */
    static void tick(MinecraftServer server, Hunt hunt) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isCreative() || p.isSpectator() || EventBots.is(p) || EventTrains.moving(p.getUUID())) continue;
            Runner r = hunt.runner(p.getUUID().toString());
            if (r == null || !r.online()) continue;
            Pos at = EventMode.pos(p);
            EventData.Station s = station(hunt, r, at);
            String place;
            boolean in;
            if (s != null) {
                place = s.id();
                in = EventData.holds(s.meta().area(), at.x() - s.origin().x(), at.y() - s.origin().y(), at.z() - s.origin().z());
            } else {
                EventData.Lobby l = hunt.data().lobby();
                if (hunt.phase() == Hunt.Phase.FINALE || hunt.phase() == Hunt.Phase.DONE || !l.scene(hunt.rules().lobby(), at)) {
                    last.remove(p.getUUID());
                    continue;
                }
                place = "lobby";
                in = EventData.holds(l.area(), at.x(), at.y(), at.z());
            }
            Stand was = last.get(p.getUUID());
            if (in) {
                if (p.onGround() || was == null || !was.place.equals(place)) last.put(p.getUUID(), new Stand(place, p.position()));
                continue;
            }
            Pos home = s != null ? s.pos() : hunt.rules().lobby();
            Vec3 to = was != null && was.place.equals(place) ? was.at : new Vec3(home.x(), home.y(), home.z());
            held.merge(p.getUUID(), 1, Integer::sum);
            Pos o = s != null ? s.origin() : new Pos(at.dim(), 0, 0, 0);
            if (p instanceof de.kronwerke.core.loadtest.LoadBot) de.kronwerke.core.KronwerkeCore.LOGGER.info("event: {} held at {}: {} {} {}", p.getGameProfile().getName(), place, at.x() - o.x(), at.y() - o.y(), at.z() - o.z());
            EventTrains.jump(p, at.dim(), to, p.getYRot(), p.getXRot(), false);
            p.setDeltaMovement(Vec3.ZERO);
            p.displayClientMessage((s != null ? Text.t("event.fence.station", "Dort geht es nicht weiter: Das Rätsel ist hier an der Station.")
                    : hunt.phase() == Hunt.Phase.ARRIVE ? Text.t("event.fence.early", "Dort geht es erst zum Finale hin. Es beginnt hier im Bahnhof.")
                            : Text.t("event.fence.lobby", "Dort geht es erst zum Finale hin. Dein Zug wartet am Bahnsteig.")).withStyle(ChatFormatting.GOLD), true);
        }
    }

    /** The station whose box the player is at, by what the hunt knows of them; null: not at one. */
    private static EventData.Station station(Hunt hunt, Runner r, Pos at) {
        Hunt.Ride ride = r.ride();
        Hunt.Place p = ride != null ? ride.boarding() ? ride.from : null : r.at();
        if (p == null || p.def.meta().area().isEmpty()) return null;
        EventData.Station s = p.def;
        // on the way there or away from it: somewhere else altogether
        boolean near = at.dim().equals(s.origin().dim()) && Math.abs(at.x() - s.pos().x()) < 130 && Math.abs(at.z() - s.pos().z()) < 130;
        return near ? s : null;
    }
}
