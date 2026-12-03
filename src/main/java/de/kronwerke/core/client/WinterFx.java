package de.kronwerke.core.client;

import de.kronwerke.core.net.KwNetwork;
import de.kronwerke.core.winter.Winter;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The winter as this client draws it (winter/Winter says what it is): snowfall around the spawn
 * whatever the weather, and snow where it would rain. Only the picture and the sounds of the
 * weather change; the two mixins that ask here do so for the game's own drawing thread only.
 */
public final class WinterFx {
    /** Blocks over which the snowfall of the zone thins out past its rim. */
    private static final double RIM = 192;

    private static volatile Winter.State state = Winter.State.NONE;

    private WinterFx() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> state = Winter.State.NONE);
    }

    public static void told(KwNetwork.WinterPayload p) {
        state = new Winter.State(p.x(), p.z(), p.half(), p.strength(), p.warmest());
    }

    /** The rain level the picture is drawn with: never less than the zone's snowfall where the eye is. */
    public static float rain(Level level, float real) {
        Winter.State s = state;
        if (s.strength() <= 0f || level.dimension() != Level.OVERWORLD || !de.kronwerke.core.net.Switches.on(de.kronwerke.core.net.Switches.WINTER)) return real;
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread() || mc.gameRenderer == null) return real;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        double out = Math.max(Math.abs(eye.x - s.x()), Math.abs(eye.z - s.z())) - s.half();
        float here = out <= 0 ? s.strength() : (float) (s.strength() * Mth.clamp(1 - out / RIM, 0, 1));
        return Math.max(real, here);
    }

    /** True where rain is to be drawn as snow. */
    public static boolean snows(Biome biome) {
        Winter.State s = state;
        return s.warmest() > 0.15f && biome.getBaseTemperature() < s.warmest() && de.kronwerke.core.net.Switches.on(de.kronwerke.core.net.Switches.WINTER) && Minecraft.getInstance().isSameThread();
    }
}
