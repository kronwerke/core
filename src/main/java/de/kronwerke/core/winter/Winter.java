package de.kronwerke.core.winter;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.config.KronwerkeConfig;
import de.kronwerke.core.net.KwNetwork;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The winter of a season, as the server sets it (asked by Samuel on 03.12.2026).
 *
 * Two things, both only seen: in a square around the spawn it always snows, whatever the
 * weather is, and everywhere else rain falls as snow. Nothing of it touches the world: no snow
 * is laid and no water freezes because of it, the weather the server knows stays what it is.
 * Biomes without rain (deserts, savannas) stay dry.
 *
 * The winter is whole until the day winter.fullUntil and then leaves over winter.fadeDays
 * days: the snowfall around the spawn thins out, and rain turns to snow only in ever colder
 * biomes, until everything is as the game has it. The server works that out from its own
 * calendar and tells the clients when they join and every few minutes; they draw it
 * (client/WinterFx).
 */
public final class Winter {
    /** What a client needs to draw the winter; strength 0 and warmest 0.15 are the game as it is. */
    public record State(int x, int z, int half, float strength, float warmest) {
        public static final State NONE = new State(0, 0, 0, 0f, 0.15f);
    }

    /** Below this base temperature the game itself lets it snow. */
    private static final float GAME = 0.15f;
    /** Above every biome with rain. */
    private static final float ALL = 2.5f;

    private static State last = State.NONE;
    private static int ticks;

    private Winter() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer p) PacketDistributor.sendToPlayer(p, payload(now()));
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (++ticks % 1200 != 0) return;
            State s = now();
            if (!s.equals(last)) PacketDistributor.sendToAllPlayers(payload(s));
        });
    }

    private static KwNetwork.WinterPayload payload(State s) {
        last = s;
        return new KwNetwork.WinterPayload(s.x(), s.z(), s.half(), s.strength(), s.warmest());
    }

    /** How much of the winter is left today: 1 whole, 0 gone. */
    static float left(LocalDate today, String fullUntil, int fadeDays) {
        if (fullUntil == null || fullUntil.isBlank()) return 1f;
        LocalDate until = LocalDate.parse(fullUntil.strip());
        long past = ChronoUnit.DAYS.between(until, today);
        if (past <= 0) return 1f;
        return fadeDays <= 0 ? 0f : Math.max(0f, 1f - (float) past / fadeDays);
    }

    public static State now() {
        try {
            if (!KronwerkeConfig.WINTER.get()) return State.NONE;
            float left = left(LocalDate.now(), KronwerkeConfig.WINTER_FULL_UNTIL.get(), KronwerkeConfig.WINTER_FADE_DAYS.get());
            int x = 0, z = 0, half = 0;
            String zone = KronwerkeConfig.WINTER_ZONE.get();
            if (!zone.isBlank()) {
                String[] p = zone.split(",");
                x = Integer.parseInt(p[0].strip());
                z = Integer.parseInt(p[1].strip());
                half = Integer.parseInt(p[2].strip()) / 2;
            }
            float strength = half > 0 ? (float) (KronwerkeConfig.WINTER_SNOWFALL.get() * left) : 0f;
            float warmest = KronwerkeConfig.WINTER_RAIN_AS_SNOW.get() ? GAME + (ALL - GAME) * left : GAME;
            return new State(x, z, half, strength, warmest);
        } catch (RuntimeException e) {
            KronwerkeCore.LOGGER.warn("The winter settings could not be read (winter.zone is x,z,size; winter.fullUntil a date like 2026-12-31); no winter until they can", e);
            return State.NONE;
        }
    }
}
