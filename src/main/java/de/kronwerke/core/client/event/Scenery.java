package de.kronwerke.core.client.event;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.client.npc.NpcFiles;
import de.kronwerke.core.client.village.ClientHunt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The landscape outside the windows of a hunt's train, drawn by the game alone: a strip of real
 * terrain the server took (event/EventScenery) and every game fetched like a villager's files,
 * baked once into vertex buffers per render layer, then drawn sliding past the car and wrapping
 * round, three copies end to end, so the ride never runs out of land. The strip lies around the
 * car's track: what stands in the car's own lane above its floor is left out, the rest is seen
 * through the windows (the car's walls hide everything else). The server is told nothing and
 * holds nothing for it; the view only names the strip, the speed and the car.
 */
public final class Scenery {
    /** How far the land on either side is moved away from the car: its nearest blocks stand 6.5 blocks from the windows. */
    private static final int GAP = 6;
    private static final RenderType[] LAYERS = {RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout(), RenderType.translucent()};
    private static final Map<String, Mesh> meshes = new HashMap<>();
    /** A strip that could not be read is not tried again every frame. */
    private static final Map<String, String> failed = new HashMap<>();
    private static long startedAt;
    private static String shown = "";

    /** A baked strip: one buffer per layer, how long it is along the track, which way the track ran when it was taken. */
    private record Mesh(Map<RenderType, VertexBuffer> buffers, int length, int first, int facing, String hash) {
        void close() {
            buffers.values().forEach(VertexBuffer::close);
        }
    }

    private Scenery() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener(Scenery::render);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> forget());
    }

    static void forget() {
        meshes.values().forEach(Mesh::close);
        meshes.clear();
        failed.clear();
        shown = "";
    }

    private static void render(RenderLevelStageEvent e) {
        RenderLevelStageEvent.Stage stage = e.getStage();
        boolean opaque = stage == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS, clear = stage == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS;
        if (!opaque && !clear) return;
        if (!ClientHunt.active() || !"ride".equals(ClientHunt.str("state"))) {
            shown = "";
            return;
        }
        JsonObject sc = ClientHunt.object("scenery");
        if (sc == null) return;
        String id = sc.get("id").getAsString();
        Mesh mesh = mesh(id);
        if (mesh == null) return;
        if (!id.equals(shown)) {
            shown = id;
            startedAt = System.nanoTime();
        }
        JsonObject car = sc.getAsJsonObject("car");
        int facing = switch (car.get("facing").getAsString()) {
            case "west" -> 1;
            case "north" -> 2;
            case "east" -> 3;
            default -> 0;
        };
        double speed = sc.has("speed") ? sc.get("speed").getAsDouble() : 12;
        Vec3 cam = e.getCamera().getPosition();
        double ax = Math.floor(car.get("x").getAsDouble()) + 0.5, ay = Math.floor(car.get("y").getAsDouble()), az = Math.floor(car.get("z").getAsDouble()) + 0.5;
        // the strip turned from the way it was taken to the way the car looks
        int turns = Math.floorMod(facing - mesh.facing, 4);
        Direction captured = Direction.from2DDataValue(mesh.facing);
        // the strip's ends do not fit each other: every second copy is mirrored (there and back), so end meets end and start meets start
        double travelled = (System.nanoTime() - startedAt) / 1e9 * speed % (2.0 * mesh.length);
        boolean alongX = captured.getStepX() != 0;
        double start = mesh.first - 0.5, end = mesh.first + mesh.length - 0.5;
        for (RenderType layer : opaque ? new RenderType[] {RenderType.solid(), RenderType.cutoutMipped(), RenderType.cutout()} : new RenderType[] {RenderType.translucent()}) {
            VertexBuffer vb = mesh.buffers.get(layer);
            if (vb == null) continue;
            layer.setupRenderState();
            ShaderInstance shader = RenderSystem.getShader();
            if (shader != null) {
                int sign = captured.getStepX() + captured.getStepZ();
                float turn = (float) (-turns * Math.PI / 2);
                Vector3f toCar = new Vector3f((float) (ax - cam.x), (float) (ay - cam.y), (float) (az - cam.z));
                for (int k = -3; k <= 3; k++) {
                    boolean mirrored = (k & 1) != 0;
                    // in the strip's own frame along its axis: copy k fills start + k * length to start + (k + 1) * length, the land moves against the train
                    double shift = (mirrored ? start + end + k * mesh.length : k * mesh.length) - sign * travelled;
                    float mx = mirrored && alongX ? -1 : 1, mz = mirrored && !alongX ? -1 : 1;
                    Matrix4f mv = new Matrix4f(e.getModelViewMatrix());
                    if (shader.CHUNK_OFFSET != null) {
                        // the fog is measured from the chunk offset alone (as for the game's own sections): the turn and the mirror
                        // stay in the matrix, everything that moves goes into the offset, turned back, so its length is the distance from the eye
                        mv.rotateY(turn).scale(mx, 1, mz);
                        Vector3f off = new Vector3f(toCar).rotateY(-turn).add((float) (alongX ? shift : 0), 0, (float) (alongX ? 0 : shift)).mul(mx, 1, mz).sub(0.5f, 0, 0.5f);
                        shader.CHUNK_OFFSET.set(off.x, off.y, off.z);
                    } else {
                        mv.translate(toCar).rotateY(turn);
                        mv.translate((float) (alongX ? shift : 0), 0, (float) (alongX ? 0 : shift));
                        mv.scale(mx, 1, mz);
                        mv.translate(-0.5f, 0, -0.5f);
                    }
                    if (mirrored) RenderSystem.disableCull();
                    vb.bind();
                    vb.drawWithShader(mv, e.getProjectionMatrix(), shader);
                    if (mirrored) RenderSystem.enableCull();
                }
                // the shader is the game's own: whatever draws with it next starts from no offset
                if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0f, 0f, 0f);
                VertexBuffer.unbind();
            }
            layer.clearRenderState();
        }
    }

    /** The strip baked, once its file is here; null until then. */
    private static Mesh mesh(String id) {
        String hash = NpcFiles.hash("event_scenery", id + ".nbt");
        Mesh m = meshes.get(id);
        if (m != null && m.hash.equals(hash)) return m;
        if (hash == null || hash.equals(failed.get(id))) return null;
        Path file = NpcFiles.file("event_scenery", id + ".nbt");
        if (file == null) return null;
        try {
            long t0 = System.nanoTime();
            Mesh fresh = bake(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()), hash);
            if (m != null) m.close();
            meshes.put(id, fresh);
            KronwerkeCore.LOGGER.info("event: scenery {} baked in {} ms", id, (System.nanoTime() - t0) / 1_000_000);
            return fresh;
        } catch (Exception ex) {
            failed.put(id, hash);
            KronwerkeCore.LOGGER.warn("event: the scenery {} could not be read", id, ex);
            return null;
        }
    }

    /** Reads the structure and bakes every block outside the car's lane, positions counted from the track's floor block. */
    private static Mesh bake(CompoundTag tag, String hash) {
        Minecraft mc = Minecraft.getInstance();
        var blocks = mc.level.holderLookup(Registries.BLOCK);
        List<BlockState> palette = new ArrayList<>();
        ListTag pal = tag.getList("palette", Tag.TAG_COMPOUND);
        for (int i = 0; i < pal.size(); i++) palette.add(NbtUtils.readBlockState(blocks, pal.getCompound(i)));
        int facing = tag.getInt("kw_facing");
        int[] origin = tag.getIntArray("kw_origin");
        int[] size = tag.getList("size", Tag.TAG_INT).stream().mapToInt(t -> ((net.minecraft.nbt.IntTag) t).getAsInt()).toArray();
        Direction fwd = Direction.from2DDataValue(facing);
        int rx = -fwd.getStepZ(), rz = fwd.getStepX();
        int lane = ClientHunt.object("scenery") != null && ClientHunt.object("scenery").has("lane") ? ClientHunt.object("scenery").get("lane").getAsInt() : 2;
        Map<BlockPos, BlockState> world = new LinkedHashMap<>();
        ListTag list = tag.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag b = list.getCompound(i);
            int[] p = b.getList("pos", Tag.TAG_INT).stream().mapToInt(t -> ((net.minecraft.nbt.IntTag) t).getAsInt()).toArray();
            BlockState st = palette.get(b.getInt("state"));
            if (st.isAir() || st.is(Blocks.STRUCTURE_VOID)) continue;
            int dx = p[0] - origin[0], dy = p[1] - origin[1], dz = p[2] - origin[2];
            int across = dx * rx + dz * rz;
            if (Math.abs(across) <= lane) {
                // the car's lane: from its floor up the track runs there; the ground under the middle line becomes the bed out to the moved land
                if (across != 0 || dy > 0) continue;
                for (int a = -(lane + GAP); a <= lane + GAP; a++) {
                    if (dy == 0 && Math.abs(a) <= lane) continue;
                    world.putIfAbsent(new BlockPos(dx + a * rx, dy, dz + a * rz), st);
                }
                continue;
            }
            // the land on either side is moved out, so its near edge stands well away from the windows
            int out = Integer.signum(across) * GAP;
            world.put(new BlockPos(dx + out * rx, dy, dz + out * rz), st);
        }
        world = lowered(world, rx, rz, lane);
        int length = Math.abs(fwd.getStepX()) == 1 ? size[0] : size[2];
        // the strip's first block along its axis, counted from the track's floor block
        int first = Math.abs(fwd.getStepX()) == 1 ? -origin[0] : -origin[2];
        Strip strip = new Strip(world, mc);
        BlockRenderDispatcher dispatcher = mc.getBlockRenderer();
        RandomSource random = RandomSource.create();
        Map<RenderType, ByteBufferBuilder> bytes = new HashMap<>();
        Map<RenderType, BufferBuilder> builders = new HashMap<>();
        PoseStack pose = new PoseStack();
        for (var en : world.entrySet()) {
            BlockPos pos = en.getKey();
            BlockState st = en.getValue();
            FluidState fluid = st.getFluidState();
            if (!fluid.isEmpty()) {
                RenderType rt = layer(ItemBlockRenderTypes.getRenderLayer(fluid));
                VertexConsumer vc = builder(rt, bytes, builders);
                // the fluid writes its corners within its section of sixteen: moved back to where it is
                int ox = pos.getX() & ~15, oy = pos.getY() & ~15, oz = pos.getZ() & ~15;
                dispatcher.renderLiquid(pos, strip, new Offset(vc, ox, oy, oz), st, fluid);
            }
            if (st.getRenderShape() != RenderShape.MODEL) continue;
            BakedModel model = dispatcher.getBlockModel(st);
            random.setSeed(st.getSeed(pos));
            for (RenderType rt : model.getRenderTypes(st, random, ModelData.EMPTY)) {
                RenderType l = layer(rt);
                pose.pushPose();
                pose.translate(pos.getX(), pos.getY(), pos.getZ());
                dispatcher.renderBatched(st, pos, strip, pose, builder(l, bytes, builders), true, random, ModelData.EMPTY, rt);
                pose.popPose();
            }
        }
        Map<RenderType, VertexBuffer> buffers = new HashMap<>();
        for (var en : builders.entrySet()) {
            MeshData data = en.getValue().build();
            if (data == null) continue;
            VertexBuffer vb = new VertexBuffer(VertexBuffer.Usage.STATIC);
            vb.bind();
            vb.upload(data);
            VertexBuffer.unbind();
            buffers.put(en.getKey(), vb);
        }
        bytes.values().forEach(ByteBufferBuilder::close);
        return new Mesh(buffers, Math.max(16, length), first, facing, hash);
    }

    /**
     * Where the track ran through a cutting, the land beside it stood higher than the car and the
     * windows looked onto a wall of dirt. Every column of land is lowered, as a whole with what grows
     * on it, until its ground lies no higher than a gentle slope rising from the car's floor: next to
     * the car level with the floor, then about one block up for every two blocks further out.
     */
    private static Map<BlockPos, BlockState> lowered(Map<BlockPos, BlockState> world, int rx, int rz, int lane) {
        Map<Long, Integer> ground = new HashMap<>();
        for (var en : world.entrySet()) {
            BlockState st = en.getValue();
            if (tree(st) || !st.isSolidRender(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO)) continue;
            BlockPos p = en.getKey();
            ground.merge(column(p), p.getY(), Math::max);
        }
        java.util.function.ToIntFunction<BlockPos> drop = p -> {
            int across = Math.abs(p.getX() * rx + p.getZ() * rz);
            Integer top = ground.get(column(p));
            if (top == null || across <= lane + GAP) return 0;
            int allowed = (int) Math.floor((across - (lane + GAP + 1)) * 0.5);
            return Math.max(0, top - allowed);
        };
        // a tree goes down as one piece, by as much as the ground under its trunk, so no crown is torn off and left floating
        Map<BlockPos, Integer> treeDrop = new HashMap<>();
        for (var en : world.entrySet()) {
            BlockPos start = en.getKey();
            if (!tree(en.getValue()) || treeDrop.containsKey(start)) continue;
            List<BlockPos> part = new ArrayList<>();
            java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
            todo.add(start);
            treeDrop.put(start, 0);
            BlockPos base = start;
            boolean baseLog = false;
            while (!todo.isEmpty()) {
                BlockPos p = todo.poll();
                part.add(p);
                boolean log = world.get(p).is(net.minecraft.tags.BlockTags.LOGS);
                if ((log && (!baseLog || p.getY() < base.getY())) || (!baseLog && !log && p.getY() < base.getY())) {
                    base = p;
                    baseLog = log;
                }
                for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                    BlockPos q = p.offset(dx, dy, dz);
                    BlockState qs = world.get(q);
                    if (qs != null && tree(qs) && !treeDrop.containsKey(q)) {
                        treeDrop.put(q, 0);
                        todo.add(q);
                    }
                }
            }
            int d = drop.applyAsInt(base);
            for (BlockPos p : part) treeDrop.put(p, d);
        }
        Map<BlockPos, BlockState> out = new LinkedHashMap<>();
        for (var en : world.entrySet()) {
            BlockPos p = en.getKey();
            Integer t = treeDrop.get(p);
            int d = t != null ? t : drop.applyAsInt(p);
            out.putIfAbsent(d == 0 ? p : p.below(d), en.getValue());
        }
        return out;
    }

    private static boolean tree(BlockState st) {
        return st.is(net.minecraft.tags.BlockTags.LOGS) || st.is(net.minecraft.tags.BlockTags.LEAVES);
    }

    private static long column(BlockPos p) {
        return ((long) p.getX() << 32) ^ (p.getZ() & 0xffffffffL);
    }

    private static RenderType layer(RenderType rt) {
        for (RenderType l : LAYERS) if (l == rt) return l;
        return rt == RenderType.tripwire() ? RenderType.translucent() : RenderType.cutout();
    }

    private static BufferBuilder builder(RenderType rt, Map<RenderType, ByteBufferBuilder> bytes, Map<RenderType, BufferBuilder> builders) {
        return builders.computeIfAbsent(rt, k -> new BufferBuilder(bytes.computeIfAbsent(k, x -> new ByteBufferBuilder(1 << 20)), VertexFormat.Mode.QUADS,
                DefaultVertexFormat.BLOCK));
    }

    /** A vertex consumer that moves every corner by an offset (fluids write theirs within their section). */
    private record Offset(VertexConsumer to, float x, float y, float z) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float vx, float vy, float vz) {
            return to.addVertex(vx + x, vy + y, vz + z);
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return to.setColor(r, g, b, a);
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return to.setUv(u, v);
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return to.setUv1(u, v);
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return to.setUv2(u, v);
        }

        @Override
        public VertexConsumer setNormal(float nx, float ny, float nz) {
            return to.setNormal(nx, ny, nz);
        }
    }

    /** The strip as a little world of its own for the block renderer: full daylight, the colours of the biome the player is in. */
    private static final class Strip implements BlockAndTintGetter {
        private final Map<BlockPos, BlockState> blocks;
        private final Minecraft mc;
        private final Biome biome;

        Strip(Map<BlockPos, BlockState> blocks, Minecraft mc) {
            this.blocks = blocks;
            this.mc = mc;
            this.biome = mc.level.getBiome(Storm.eye(mc).blockPosition()).value();
        }

        @Override
        public float getShade(Direction d, boolean shade) {
            return mc.level.getShade(d, shade);
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return mc.level.getLightEngine();
        }

        @Override
        public int getBrightness(LightLayer layer, BlockPos pos) {
            return layer == LightLayer.SKY ? 15 : 0;
        }

        @Override
        public int getRawBrightness(BlockPos pos, int darkening) {
            return 15 - darkening;
        }

        @Override
        public boolean canSeeSky(BlockPos pos) {
            return true;
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return resolver.getColor(biome, pos.getX(), pos.getZ());
        }

        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            BlockState s = blocks.get(pos);
            return s == null ? Blocks.AIR.defaultBlockState() : s;
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return 512;
        }

        @Override
        public int getMinBuildHeight() {
            return -256;
        }
    }
}
