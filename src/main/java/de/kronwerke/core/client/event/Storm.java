package de.kronwerke.core.client.event;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.shaders.FogShape;

import de.kronwerke.core.client.village.ClientHunt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The snowstorm round a riding train: a thick cold fog close round the car, so the land outside
 * fades into white a few blocks past the windows and nothing further off is seen (not the void,
 * not the ends of the strip, not the other travel cars), and snow streaming past the glass.
 * In a travel car it is thick; at a station in the train's world (each station a scene of its
 * own in the void) it is lighter, so the scene is seen and its far edge and the void behind are
 * not. The sky itself is not drawn in the storm (mixin/EventSkyMixin), the fog colour fills it.
 */
public final class Storm {
    /** The fog: clear up to NEAR blocks from the eye, all white from FAR on. */
    static final float NEAR = 5f, FAR = 30f;
    /** The lighter fog at a station in the train's world. */
    static final float STATION_NEAR = 12f, STATION_FAR = 60f;
    private static final String TRAIN_WORLD = "kronwerke:testworld";
    /** A cold light grey-blue. */
    private static final float RED = 0.80f, GREEN = 0.84f, BLUE = 0.89f;
    private static final RandomSource RANDOM = RandomSource.create();
    private static boolean on;
    /** On, but at a station rather than in a riding car. */
    private static boolean light;

    private Storm() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((ViewportEvent.RenderFog e) -> {
            if (!on) return;
            boolean sky = e.getMode() == FogRenderer.FogMode.FOG_SKY;
            e.setNearPlaneDistance(sky ? 0f : light ? STATION_NEAR : NEAR);
            e.setFarPlaneDistance(sky ? 2f : light ? STATION_FAR : FAR);
            e.setFogShape(FogShape.SPHERE);
            e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeFogColor e) -> {
            if (!on) return;
            e.setRed(RED);
            e.setGreen(GREEN);
            e.setBlue(BLUE);
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> on = false);
    }

    /** True while the storm is drawn. */
    public static boolean on() {
        return on;
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            on = false;
            light = false;
            return;
        }
        JsonObject sc = TrainFx.riding() ? ClientHunt.object("scenery") : null;
        JsonObject car = sc == null ? null : sc.getAsJsonObject("car");
        // without a scenery the ride alone says it; with one, the player is to be in that car (not yet or no more in a station's)
        boolean riding = TrainFx.riding() && (car == null || inCar(mc, car));
        light = !riding && ClientHunt.active() && TRAIN_WORLD.equals(mc.level.dimension().location().toString());
        on = riding || light;
        if (riding && car != null && !mc.isPaused()) snow(mc, sc, car);
    }

    /** Whom the view belongs to: the player, or the one a commentator's camera follows. */
    static net.minecraft.world.entity.Entity eye(Minecraft mc) {
        return mc.getCameraEntity() != null ? mc.getCameraEntity() : mc.player;
    }

    private static boolean inCar(Minecraft mc, JsonObject car) {
        if (car.has("dim") && !car.get("dim").getAsString().equals(mc.level.dimension().location().toString())) return false;
        var eye = eye(mc);
        double dx = eye.getX() - car.get("x").getAsDouble(), dy = eye.getY() - car.get("y").getAsDouble(), dz = eye.getZ() - car.get("z").getAsDouble();
        return Math.abs(dx) < 16 && Math.abs(dz) < 16 && dy > -4 && dy < 8;
    }

    /** A few flakes a tick, outside the car on both sides, blown past the windows against the way the train goes. */
    private static void snow(Minecraft mc, JsonObject sc, JsonObject car) {
        int count = switch (mc.options.particles().get()) {
            case ALL -> 16;
            case DECREASED -> 6;
            case MINIMAL -> 1;
        };
        if (mc.options.particles().get() == ParticleStatus.MINIMAL && RANDOM.nextInt(3) != 0) return;
        TextureAtlas atlas = mc.getTextureManager().getTexture(TextureAtlas.LOCATION_PARTICLES) instanceof TextureAtlas a ? a : null;
        if (atlas == null) return;
        Direction fwd = switch (car.get("facing").getAsString()) {
            case "west" -> Direction.WEST;
            case "north" -> Direction.NORTH;
            case "east" -> Direction.EAST;
            default -> Direction.SOUTH;
        };
        int fx = fwd.getStepX(), fz = fwd.getStepZ(), rx = -fz, rz = fx;
        int lane = sc.has("lane") ? sc.get("lane").getAsInt() : 3;
        double wind = (sc.has("speed") ? sc.get("speed").getAsDouble() : 12) / 20;
        double cx = Math.floor(car.get("x").getAsDouble()) + 0.5, cy = Math.floor(car.get("y").getAsDouble()), cz = Math.floor(car.get("z").getAsDouble()) + 0.5;
        // along the track from where the player stands, more ahead than behind: the wind carries them back past the windows
        double along0 = (eye(mc).getX() - cx) * fx + (eye(mc).getZ() - cz) * fz;
        for (int i = 0; i < count; i++) {
            double across = (RANDOM.nextBoolean() ? 1 : -1) * (lane + 1.2 + RANDOM.nextDouble() * 8);
            double along = along0 - 14 + RANDOM.nextDouble() * 38;
            double x = cx + fx * along + rx * across, y = cy - 1 + RANDOM.nextDouble() * 7, z = cz + fz * along + rz * across;
            double gust = (RANDOM.nextDouble() - 0.5) * 0.06;
            Flake f = new Flake(mc.level, x, y, z, atlas);
            f.setParticleSpeed(-fx * wind + rx * gust, -0.06 - RANDOM.nextDouble() * 0.06, -fz * wind + rz * gust);
            mc.particleEngine.add(f);
        }
    }

    /** One flake: a small white dot that keeps its speed, goes through nothing it meets and fades in and out. */
    private static final class Flake extends TextureSheetParticle {
        Flake(ClientLevel level, double x, double y, double z, TextureAtlas atlas) {
            super(level, x, y, z);
            setSprite(atlas.getSprite(ResourceLocation.withDefaultNamespace("generic_" + (1 + random.nextInt(3)))));
            lifetime = 30 + random.nextInt(20);
            quadSize = 0.1f + random.nextFloat() * 0.1f;
            gravity = 0f;
            friction = 1f;
            hasPhysics = false;
            float shade = 0.92f + random.nextFloat() * 0.08f;
            setColor(shade, shade, Math.min(1f, shade + 0.05f));
            alpha = 0f;
        }

        @Override
        public void tick() {
            super.tick();
            alpha = Math.min(1f, Math.min(age / 4f, (lifetime - age) / 6f));
        }

        @Override
        public int getLightColor(float partialTick) {
            return 0xF000F0;
        }

        @Override
        public ParticleRenderType getRenderType() {
            return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
        }
    }
}
