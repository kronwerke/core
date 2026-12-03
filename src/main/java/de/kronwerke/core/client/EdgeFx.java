package de.kronwerke.core.client;

import org.joml.Matrix4f;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.worldgen.WorldEdge;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * What is seen where the world ends (worldgen/WorldEdge).
 *
 * The world itself is left alone up to its last block. On the planes of the edge stands the
 * void: a wall drawn after the world, at its true place and depth, so the world in front of it
 * hides it and nothing behind it shows. The wall is seen as far as the world is, and fades
 * with it. With the eye outside the world the void is all around instead, wherever the world
 * is not. The picture in it comes from shaders/core/void.
 */
public final class EdgeFx {
    /** The blocks that hang in the void; the last is the texture the game shows when one is missing. */
    private static final String[] BLOCKS = {"block/stone", "block/dirt", "block/cobblestone", "block/oak_planks", "block/deepslate", "block/diamond_ore", "block/oak_log"};
    private static final int TIME_WRAP = 72000;

    private static ShaderInstance shader;

    private EdgeFx() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterShadersEvent e) -> {
            try {
                e.registerShader(new ShaderInstance(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "void"), DefaultVertexFormat.POSITION), sh -> shader = sh);
            } catch (Exception ex) {
                KronwerkeCore.LOGGER.warn("The void shader did not load, the edge of the world stays bare", ex);
            }
        });
        NeoForge.EVENT_BUS.addListener(EdgeFx::onStage);
        EdgeTrip.register();
    }

    private static void onStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || shader == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        WorldEdge.Box box = de.kronwerke.core.net.Switches.on(de.kronwerke.core.net.Switches.EDGE_PICTURE) ? WorldEdge.seen(mc.level.dimension()) : null;
        if (box == null) {
            trip(event);
            return;
        }
        Vec3 cam = event.getCamera().getPosition();
        float reach = mc.options.getEffectiveRenderDistance() * 16f;
        boolean inside = box.holds(cam.x, cam.z);
        if (inside && Math.min(Math.min(cam.x - box.minX(), box.maxX() - cam.x), Math.min(cam.z - box.minZ(), box.maxZ() - cam.z)) > reach) {
            trip(event);
            return;
        }

        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        // x and z in a frame wrapped at 4096 blocks: small numbers for the shader, and the same blocks at the same places
        double baseX = Math.floor(cam.x / 4096) * 4096, baseZ = Math.floor(cam.z / 4096) * 4096;
        shader.safeGetUniform("Time").set(((mc.level.getGameTime() % TIME_WRAP) + partial) / 20f);
        shader.safeGetUniform("Eye").set((float) (cam.x - baseX), (float) cam.y, (float) (cam.z - baseZ));
        shader.safeGetUniform("Box").set((float) (box.minX() - baseX), (float) (box.minZ() - baseZ), (float) (box.maxX() - baseX), (float) (box.maxZ() - baseZ));
        shader.safeGetUniform("Reach").set(reach);
        shader.safeGetUniform("Inside").set(inside ? 1f : 0f);
        shader.safeGetUniform("SpritesA").set(sprites(mc, 0));
        shader.safeGetUniform("SpritesB").set(sprites(mc, 4));

        RenderSystem.setShader(() -> shader);
        RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(org.lwjgl.opengl.GL11.GL_LEQUAL);
        RenderSystem.depthMask(inside);
        RenderSystem.disableCull();
        // the camera's rotation sits in the event's matrix; the vertices stay places relative to the eye
        org.joml.Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.mul(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        if (inside) {
            // a hair outside the plane, so it never fights with a face that lies on it
            float gap = 0.002f;
            float x0 = (float) (Math.max(box.minX(), cam.x - reach) - cam.x), x1 = (float) (Math.min(box.maxX(), cam.x + reach) - cam.x);
            float z0 = (float) (Math.max(box.minZ(), cam.z - reach) - cam.z), z1 = (float) (Math.min(box.maxZ(), cam.z + reach) - cam.z);
            float west = (float) (box.minX() - cam.x) - gap, east = (float) (box.maxX() - cam.x) + gap;
            float north = (float) (box.minZ() - cam.z) - gap, south = (float) (box.maxZ() - cam.z) + gap;
            if (-west <= reach) wallX(b, west, z0, z1, reach);
            if (east <= reach) wallX(b, east, z0, z1, reach);
            if (-north <= reach) wallZ(b, north, x0, x1, reach);
            if (south <= reach) wallZ(b, south, x0, x1, reach);
        } else {
            float r = 60f;
            float[][] faces = {
                    {-1, -1, -1, 1, -1, -1, 1, 1, -1, -1, 1, -1},
                    {1, -1, 1, -1, -1, 1, -1, 1, 1, 1, 1, 1},
                    {-1, -1, 1, -1, -1, -1, -1, 1, -1, -1, 1, 1},
                    {1, -1, -1, 1, -1, 1, 1, 1, 1, 1, 1, -1},
                    {-1, 1, -1, 1, 1, -1, 1, 1, 1, -1, 1, 1},
                    {-1, -1, 1, 1, -1, 1, 1, -1, -1, -1, -1, -1}};
            for (float[] f : faces) {
                for (int i = 0; i < 4; i++) b.addVertex(f[i * 3] * r, f[i * 3 + 1] * r, f[i * 3 + 2] * r);
            }
        }
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        trip(event);
    }

    // ---- the picture of the way in ----

    private static final ResourceLocation TRIP = ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "shaders/post/trip.json");
    private static net.minecraft.client.renderer.PostChain trip;
    private static boolean tripFailed;
    private static int tripW, tripH;

    /** Resource reloads drop the chain, so it is read again with the new shaders. */
    public static void onReload() {
        if (trip != null) trip.close();
        trip = null;
        tripFailed = false;
    }

    /** Over the whole picture, last: after a post pass the depth buffer is no longer the world's. */
    private static void trip(RenderLevelStageEvent event) {
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float strength = EdgeTrip.deep(partial), flash = EdgeTrip.flash(partial);
        if (strength <= 0.004f && flash <= 0.004f) return;
        Minecraft mc = Minecraft.getInstance();
        if (trip == null && !tripFailed) {
            try {
                trip = new net.minecraft.client.renderer.PostChain(mc.getTextureManager(), mc.getResourceManager(), mc.getMainRenderTarget(), TRIP);
                tripW = tripH = 0;
            } catch (Exception e) {
                KronwerkeCore.LOGGER.warn("The post shader {} did not load, the way past the edge goes without it", TRIP, e);
                tripFailed = true;
            }
        }
        if (trip == null) return;
        if (tripW != mc.getWindow().getWidth() || tripH != mc.getWindow().getHeight()) {
            tripW = mc.getWindow().getWidth();
            tripH = mc.getWindow().getHeight();
            trip.resize(tripW, tripH);
        }
        trip.setUniform("Strength", strength);
        trip.setUniform("Time", EdgeTrip.seconds(partial));
        trip.setUniform("Flash", flash);
        trip.setUniform("Calm", EdgeTrip.calm() ? 1f : 0f);
        trip.process(partial);
        mc.getMainRenderTarget().bindWrite(false);
    }

    private static void wallX(BufferBuilder b, float x, float z0, float z1, float reach) {
        b.addVertex(x, -reach, z0);
        b.addVertex(x, -reach, z1);
        b.addVertex(x, reach, z1);
        b.addVertex(x, reach, z0);
    }

    private static void wallZ(BufferBuilder b, float z, float x0, float x1, float reach) {
        b.addVertex(x0, -reach, z);
        b.addVertex(x1, -reach, z);
        b.addVertex(x1, reach, z);
        b.addVertex(x0, reach, z);
    }

    /** Four textures of the block atlas from index first on, one to a column: u0 v0 u1 v1. */
    private static Matrix4f sprites(Minecraft mc, int first) {
        float[] m = new float[16];
        for (int i = 0; i < 4; i++) {
            int n = first + i;
            ResourceLocation id = n < BLOCKS.length ? ResourceLocation.withDefaultNamespace(BLOCKS[n]) : MissingTextureAtlasSprite.getLocation();
            TextureAtlasSprite s = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(id);
            m[i * 4] = s.getU0();
            m[i * 4 + 1] = s.getV0();
            m[i * 4 + 2] = s.getU1();
            m[i * 4 + 3] = s.getV1();
        }
        return new Matrix4f().set(m);
    }
}
