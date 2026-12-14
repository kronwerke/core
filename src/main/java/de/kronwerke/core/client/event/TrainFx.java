package de.kronwerke.core.client.event;

import de.kronwerke.core.client.village.ClientHunt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * How a train of the hunt feels in the game: the tunnel (the view goes dark for a moment while
 * the server moves the player from one car to an identical one, and comes back once the jump
 * has come), the wheels on the rails while the train rides (a quiet rolling loop and the clack
 * of the rail joints), and a slight sway of the car, small enough not to make anybody ill.
 * Everything here is the game's own; the server only says "tunnel" and, in the view, "ride".
 */
public final class TrainFx {
    private static final long IN = 260_000_000L, OUT = 420_000_000L, MAX = 2_500_000_000L, AFTER = 180_000_000L;
    private static long tunnelAt, jumpedAt;
    private static Vec3 last;
    private static Rolling rolling;
    private static long nextClack;

    private TrainFx() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (RenderGuiEvent.Post e) -> {
            float a = dark();
            if (a <= 0) return;
            var g = e.getGuiGraphics();
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), ((int) (a * 245) << 24) | 0x05060a);
            g.pose().popPose();
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles e) -> {
            if (!riding() || !Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
            double t = System.nanoTime() / 1e9;
            // two slow waves that do not repeat often; under half a degree
            e.setRoll(e.getRoll() + (float) (Math.sin(t * 2.1) * 0.28 + Math.sin(t * 0.77 + 1.3) * 0.17));
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            tunnelAt = 0;
            if (rolling != null) rolling.end();
            rolling = null;
        });
    }

    /** The server says: a tunnel now, the jump comes in so many ticks. */
    public static void tunnel(int ticks) {
        tunnelAt = System.nanoTime();
        jumpedAt = 0;
        Minecraft mc = Minecraft.getInstance();
        last = mc.player == null ? null : Storm.eye(mc).position();
    }

    /** How dark the view is: 0 none, 1 black. */
    static float dark() {
        if (tunnelAt == 0) return 0;
        long now = System.nanoTime(), since = now - tunnelAt;
        if (since > MAX + OUT) {
            tunnelAt = 0;
            return 0;
        }
        float in = Math.min(1f, since / (float) IN);
        long end = jumpedAt != 0 ? jumpedAt + AFTER : tunnelAt + MAX;
        if (now < end) return in;
        float out = (now - end) / (float) OUT;
        if (out >= 1) {
            tunnelAt = 0;
            return 0;
        }
        return in * (1 - out);
    }

    static boolean riding() {
        return ClientHunt.active() && "ride".equals(ClientHunt.str("state"));
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        // the jump: the player is somewhere else from one tick to the next
        if (tunnelAt != 0 && jumpedAt == 0) {
            Vec3 now = Storm.eye(mc).position();
            if (last != null && now.distanceToSqr(last) > 64) jumpedAt = System.nanoTime();
            last = now;
        }
        boolean ride = riding();
        if (ride && (rolling == null || rolling.isStopped())) {
            rolling = new Rolling();
            mc.getSoundManager().play(rolling);
        }
        if (ride && System.nanoTime() >= nextClack) {
            // the joints of the rails: ta-tam ... ta-tam
            clack(mc, 0.9f);
            nextClack = System.nanoTime() + 1_150_000_000L;
            later = System.nanoTime() + 150_000_000L;
        }
        if (later != 0 && System.nanoTime() >= later) {
            later = 0;
            if (ride) clack(mc, 0.8f);
        }
    }

    private static long later;

    private static void clack(Minecraft mc, float pitch) {
        // under whom the view belongs to (a commentator's own player stands elsewhere while the camera follows a rider)
        var eye = Storm.eye(mc);
        mc.getSoundManager().play(new SimpleSoundInstance(SoundEvents.CHAIN_STEP, SoundSource.AMBIENT, 0.25f, pitch, RandomSource.create(), eye.getX(), eye.getY() - 1, eye.getZ()));
    }

    /** The rolling of the wheels while the train rides; it ends by itself when the ride does. */
    private static final class Rolling extends AbstractTickableSoundInstance {
        Rolling() {
            super(SoundEvents.MINECART_INSIDE, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            volume = 0.01f;
            pitch = 0.75f;
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public void tick() {
            if (!riding()) {
                volume -= 0.02f;
                if (volume <= 0) stop();
                return;
            }
            volume = Mth.clamp(volume + 0.01f, 0, 0.22f);
        }

        void end() {
            stop();
        }
    }
}
