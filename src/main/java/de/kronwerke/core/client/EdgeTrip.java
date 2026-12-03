package de.kronwerke.core.client;

import de.kronwerke.core.edge.EdgeWatch;
import de.kronwerke.core.net.KwNetwork;
import de.kronwerke.core.worldgen.WorldEdge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The way in, past the edge of the world, for the player at this screen.
 *
 * The body stays within a few blocks of the edge (the server sees to that, edge/EdgeWatch, and
 * this side stops its own steps so nothing jerks). What the keys would have walked is counted
 * as depth instead, and the eye travels: the camera leaves the body behind and moves out by
 * several blocks for each block of depth, so the world really falls back behind and the blocks
 * of the void really pass. On top the view widens, tilts and at last turns over, and the
 * picture comes apart (shaders/post/trip). Walking back counts the depth down again. At
 * EdgeWatch.DEEP the server sets the player down at the spawn, and the picture falls into one
 * point and opens again there.
 *
 * With "fewer flashes" in the client's settings the turning, tearing and the flash are left out.
 */
public final class EdgeTrip {
    /** Blocks the eye travels for one block of depth. */
    private static final float STRETCH = 3.5f;

    private static float depth, lastDepth;
    private static double outX, outZ;       // the way out of the world, from where the player stands
    private static double heldY;
    private static boolean beyond;
    private static int sendIn;
    private static long backAt = Long.MIN_VALUE;   // game time of the return

    private EdgeTrip() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener(EdgeTrip::onFov);
        NeoForge.EVENT_BUS.addListener(EdgeTrip::onAngles);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            WorldEdge.told("");
            depth = lastDepth = 0;
            beyond = false;
        });
    }

    /** The server's word: where the edge lies, and whether it has just brought the player back. */
    public static void told(KwNetwork.EdgePayload payload) {
        WorldEdge.told(payload.box());
        if (payload.event() == 1) {
            Minecraft mc = Minecraft.getInstance();
            backAt = mc.level == null ? Long.MIN_VALUE : mc.level.getGameTime();
            if (voice != null) voice.end();
            if (de.kronwerke.core.net.Switches.on(de.kronwerke.core.net.Switches.EDGE_TRIP)) {
                mc.getSoundManager().play(new net.minecraft.client.resources.sounds.SimpleSoundInstance(BACK.getLocation(), net.minecraft.sounds.SoundSource.AMBIENT,
                        0.9f, 1f, net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom(), false, 0,
                        net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE, 0, 0, 0, true));
            }
            depth = lastDepth = 0;
            beyond = false;
        }
    }

    static float depth(float partial) {
        return Mth.lerp(partial, lastDepth, depth);
    }

    /** How far in, eased: 0 at the edge, 1 where the world takes the player back. */
    static float deep(float partial) {
        if (!de.kronwerke.core.net.Switches.on(de.kronwerke.core.net.Switches.EDGE_TRIP)) return 0f;     // the way in is still counted and the world still gives back, only nothing of it is drawn
        float k = Mth.clamp(depth(partial) / EdgeWatch.DEEP, 0f, 1f);
        return k * k * (3 - 2 * k);
    }

    /** The two seconds after the return: 1 at once, 0 when it is over. */
    static float flash(float partial) {
        if (!de.kronwerke.core.net.Switches.on(de.kronwerke.core.net.Switches.EDGE_TRIP)) return 0f;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || backAt == Long.MIN_VALUE) return 0f;
        float since = mc.level.getGameTime() - backAt + partial;
        if (since < 0 || since >= 40) return 0f;
        float t = 1 - since / 40f;
        return t * t;
    }

    /** The game's clock in seconds, so the picture keeps the game's pace. */
    static float seconds(float partial) {
        Minecraft mc = Minecraft.getInstance();
        return mc.level == null ? 0f : ((mc.level.getGameTime() % 72000) + partial) / 20f;
    }

    static boolean calm() {
        return de.kronwerke.core.config.KronwerkeClientConfig.fewerFlashes();
    }

    /** How far the eye is from the body, for the camera. */
    public static Vec3 away(float partial) {
        if (!de.kronwerke.core.net.Switches.on(de.kronwerke.core.net.Switches.EDGE_TRIP)) return Vec3.ZERO;
        float d = depth(partial);
        return d <= 0.001f ? Vec3.ZERO : new Vec3(outX * d * STRETCH, 0, outZ * d * STRETCH);
    }

    // The sounds are the client's own (sounds.json); they are no registered sound events, so a server knows nothing of them.
    private static final net.minecraft.sounds.SoundEvent VOID = net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(de.kronwerke.core.KronwerkeCore.MOD_ID, "edge.void"));
    private static final net.minecraft.sounds.SoundEvent BACK = net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(de.kronwerke.core.KronwerkeCore.MOD_ID, "edge.back"));
    private static Voice voice;
    private static int waited;

    /** The nothing's voice: a tone that sinks for ever, louder and lower the deeper the player is, gone when the player is out. */
    private static final class Voice extends net.minecraft.client.resources.sounds.AbstractTickableSoundInstance {
        Voice() {
            super(VOID, net.minecraft.sounds.SoundSource.AMBIENT, net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom());
            this.looping = true;
            this.delay = 0;
            this.relative = true;
            this.attenuation = Attenuation.NONE;
            this.volume = 0.001f;
        }

        @Override
        public void tick() {
            float k = Mth.clamp(depth / EdgeWatch.DEEP, 0f, 1f);
            if (depth <= 0.01f || !de.kronwerke.core.net.Switches.on(de.kronwerke.core.net.Switches.EDGE_TRIP)) {
                stop();
                return;
            }
            // a step in is heard at once; from there it grows with the way
            this.volume = Math.max(0.001f, 0.1f + 0.6f * k);
            this.pitch = 1f - 0.28f * k;
        }

        void end() {
            stop();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }

    private static void sound(Minecraft mc) {
        if (depth <= 0.01f || !de.kronwerke.core.net.Switches.on(de.kronwerke.core.net.Switches.EDGE_TRIP)) return;
        if (voice != null && !voice.isStopped() && (mc.getSoundManager().isActive(voice) || ++waited < 60)) return;
        // none yet, or the last one ended, or the sound engine never took it up (no device, everything muted): one try every three seconds, not one a tick
        if (voice != null) voice.end();
        waited = 0;
        voice = new Voice();
        mc.getSoundManager().play(voice);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        lastDepth = depth;
        if (p != null && mc.level != null && !mc.isPaused()) sound(mc);
        if (p == null || mc.level == null || mc.isPaused()) return;
        WorldEdge.Box box = WorldEdge.seen(mc.level.dimension());
        if (box == null || p.isSpectator() || box.holds(p.getX(), p.getZ())) {
            beyond = false;
            depth = Math.max(0f, depth - 4f);
            return;
        }
        double inX = Mth.clamp(p.getX(), box.minX(), box.maxX()), inZ = Mth.clamp(p.getZ(), box.minZ(), box.maxZ());
        double dx = p.getX() - inX, dz = p.getZ() - inZ, len = Math.sqrt(dx * dx + dz * dz);
        if (len > 1e-3) {
            outX = dx / len;
            outZ = dz / len;
        }
        if (!beyond) {
            beyond = true;
            heldY = p.getY();
        }
        // what the keys ask for, as a direction in the world
        float yaw = p.getYRot() * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        double mx = p.input.forwardImpulse * fx + p.input.leftImpulse * fz, mz = p.input.forwardImpulse * fz - p.input.leftImpulse * fx;
        double out = mx * outX + mz * outZ;
        depth = Mth.clamp(depth + (float) out * (p.isSprinting() ? 0.28f : 0.2f), 0f, EdgeWatch.DEEP + 2f);
        // the body stays: a step outwards fades the further out it is, and the way back is walked in depth first
        Vec3 v = p.getDeltaMovement();
        double vo = v.x * outX + v.z * outZ, tx = v.x - vo * outX, tz = v.z - vo * outZ;
        if (vo > 0) vo *= Math.max(0, 1 - box.over(p.getX(), p.getZ()) / (EdgeWatch.REACH - 0.5));
        else if (depth > 0.5f) vo = 0;
        p.setDeltaMovement(tx * 0.5 + vo * outX, 0, tz * 0.5 + vo * outZ);
        if (Math.abs(p.getY() - heldY) > 0.05) p.setPos(p.getX(), heldY, p.getZ());
        if (--sendIn <= 0) {
            sendIn = 4;
            PacketDistributor.sendToServer(new KwNetwork.EdgeDepthPayload(depth));
        }
    }

    private static void onFov(ViewportEvent.ComputeFov event) {
        float k = deep((float) event.getPartialTick());
        if (k <= 0) return;
        double wide = event.getFOV() * (1 + 0.45 * k + (calm() ? 0 : 0.05 * k * Mth.sin(seconds((float) event.getPartialTick()) * 2f)));
        event.setFOV(Math.min(160, wide));
    }

    private static void onAngles(ViewportEvent.ComputeCameraAngles event) {
        float k = deep((float) event.getPartialTick());
        if (k <= 0) return;
        float sway = k * (calm() ? 4f : 14f) * Mth.sin(seconds((float) event.getPartialTick()) * 0.7f);
        // deep in, up and down change places
        float over = calm() ? 0f : Mth.clamp((k - 0.6f) / 0.4f, 0f, 1f);
        event.setRoll(event.getRoll() + sway + over * over * (3 - 2 * over) * 180f);
    }
}
