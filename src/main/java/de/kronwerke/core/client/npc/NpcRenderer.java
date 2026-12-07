package de.kronwerke.core.client.npc;

import java.util.function.Function;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;

import de.kronwerke.core.npc.NpcEntity;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.NeoForgeRenderTypes;

/**
 * Draws a villager: every box of its model, placed by its bones. A bone's turn is the sum of
 * its rest, the animation that plays, what never stops swaying, and for the head a look at
 * whoever stands near. The sums and the order of the turns are those of tools/npc/anim.py, so
 * a preview drawn there and the figure here stand the same. When one animation gives way to
 * another, the figure eases from where it was into the new one instead of jumping. While it says
 * a line over what it does (a phrase), the mouth is that line's, whatever the movement shows.
 *
 * Glowing boxes give light instead of taking it: they are drawn at full brightness on every
 * side. The bones the model names as lights shine brighter with an animation's value "glow"
 * and shed a light round themselves, as tools/npc/fast.py draws them.
 *
 * The model's units are a sixteenth of a block, x to the figure's left, y up, z to its back.
 */
public class NpcRenderer extends EntityRenderer<NpcEntity> {
    private static final float[][] NORMALS = {{0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
    /** A box's corners per face, from the face's top left clockwise as seen from outside; 0 is the low and 1 the high side of x, y, z. */
    private static final int[][][] CORNERS = {
            {{0, 1, 0}, {1, 1, 0}, {1, 0, 0}, {0, 0, 0}}, {{1, 1, 1}, {0, 1, 1}, {0, 0, 1}, {1, 0, 1}},
            {{0, 1, 1}, {0, 1, 0}, {0, 0, 0}, {0, 0, 1}}, {{1, 1, 0}, {1, 1, 1}, {1, 0, 1}, {1, 0, 0}},
            {{0, 1, 1}, {1, 1, 1}, {1, 1, 0}, {0, 1, 0}}, {{0, 0, 0}, {1, 0, 0}, {1, 0, 1}, {0, 0, 1}}};
    private static final float BLEND = 0.3f;        // seconds over which the figure eases into an animation and out of it to rest
    private static final float TURN = 60, NOD_UP = 28, NOD_DOWN = 22;     // degrees: how far a neck turns from the body, and lifts and bows the head
    private static final float BRIGHTER = 0.6f;     // a light at "glow" 1 is this much brighter than full brightness
    private static final float HALO = 0.55f, HALO_STRENGTH = 0.75f, HALO_COVER = 0.3f;  // blocks round a light, and how its light lies over what is behind it

    /** What gives light, laid onto itself once more: added to what is drawn there already. */
    private static final Function<ResourceLocation, RenderType> BRIGHT = Util.memoize(texture -> RenderType.create("kronwerke_npc_bright", DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS, 1536, false, true, RenderType.CompositeState.builder().setShaderState(RenderStateShard.RENDERTYPE_EYES_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, false, false)).setTransparencyState(RenderStateShard.ADDITIVE_TRANSPARENCY)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE).setCullState(RenderStateShard.NO_CULL).createCompositeState(false)));
    /** The light round a light: its colour added to what lies behind it, which it covers a little at the same time (as fast.py lays its glow over a picture). */
    private static final RenderStateShard.TransparencyStateShard COVERING = new RenderStateShard.TransparencyStateShard("kronwerke_npc_covering", () -> {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
    }, () -> {
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
    });
    private static final Function<ResourceLocation, RenderType> HALO_TYPE = Util.memoize(texture -> RenderType.create("kronwerke_npc_halo", DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS, 256, false, true, RenderType.CompositeState.builder().setShaderState(RenderStateShard.RENDERTYPE_EYES_SHADER)
                    .setTextureState(new RenderStateShard.TextureStateShard(texture, true, false)).setTransparencyState(COVERING)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE).setCullState(RenderStateShard.NO_CULL).createCompositeState(false)));

    public NpcRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 0.4f;
    }

    @Override
    public ResourceLocation getTextureLocation(NpcEntity entity) {
        NpcAssets.Model m = NpcAssets.model(entity.kind());
        return m == null ? ResourceLocation.withDefaultNamespace("textures/entity/steve.png") : m.texture();
    }

    /** The turn of anim.py's rot(): nod about x, then lean about z, then turn about y. */
    static Matrix3f rot(float x, float y, float z) {
        float a = x * Mth.DEG_TO_RAD, b = y * Mth.DEG_TO_RAD, c = z * Mth.DEG_TO_RAD;
        float cx = Mth.cos(a), sx = Mth.sin(a), cy = Mth.cos(b), sy = Mth.sin(b), cz = Mth.cos(c), sz = Mth.sin(c);
        // JOML wants columns: m(column)(row)
        Matrix3f nod = new Matrix3f(1, 0, 0, 0, cx, -sx, 0, sx, cx);
        Matrix3f lean = new Matrix3f(cz, -sz, 0, sz, cz, 0, 0, 0, 1);
        Matrix3f turn = new Matrix3f(cy, 0, sy, 0, 1, 0, -sy, 0, cy);
        return turn.mul(lean).mul(nod);
    }

    /** anim.py's heading(): how far a turn takes the x axis round the vertical, in degrees; for rot(x, y, z) that is y, whatever x and z (z within 90). */
    static float heading(Matrix3f m) {
        return (float) Math.atan2(m.m02, m.m00) * Mth.RAD_TO_DEG;
    }

    /** What a look of `add` degrees may add to a head that stands at `base`: as far as the neck reaches, and never further out than an animation has put it. */
    static float reach(float base, float add, float low, float high) {
        return Mth.clamp(base + add, Math.min(base, low), Math.max(base, high)) - base;
    }

    /** The animation an act stands for, or null. */
    private static NpcAssets.Anim animOf(String kind, String act) {
        if (act.startsWith("line:")) {
            NpcAssets.Lines lines = NpcAssets.lines(kind);
            NpcAssets.Line line = lines == null ? null : lines.lines().get(act.substring(5));
            return line == null || line.animation() == null ? null : NpcAssets.anim(kind, line.animation());
        }
        return act.startsWith("anim:") ? NpcAssets.anim(kind, act.substring(5)) : null;
    }

    /** A bone as an animation has it at a moment, eased out to rest over the animation's end: angles, shift and size. */
    private static void sample(NpcAssets.Anim anim, float at, int bone, float[] rest, float[] a, float[] move, float[] size) {
        a[0] = rest[0];
        a[1] = rest[1];
        a[2] = rest[2];
        move[0] = move[1] = move[2] = 0;
        size[0] = size[1] = size[2] = 1;
        if (anim == null) return;
        float weight = Mth.clamp((anim.seconds() - at) / BLEND, 0, 1);
        float[][] track = anim.rots().get(bone);
        if (track != null) {
            NpcAssets.Anim.sample(track, at * anim.rate(), a);
            for (int c = 0; c < 3; c++) a[c] = rest[c] + (a[c] - rest[c]) * weight;
        }
        track = anim.moves().get(bone);
        if (track != null) {
            NpcAssets.Anim.sample(track, at * anim.rate(), move);
            for (int c = 0; c < 3; c++) move[c] *= weight;
        }
        track = anim.sizes().get(bone);
        if (track != null) {
            NpcAssets.Anim.sample(track, at * anim.rate(), size);
            for (int c = 0; c < 3; c++) size[c] = 1 + (size[c] - 1) * weight;
        }
    }

    /** An animation's value "glow" at a moment, eased out to the rest's over the animation's end as the bones are. */
    private static float glow(NpcAssets.Anim anim, float at, float rest) {
        if (anim == null || !anim.values().containsKey("glow")) return rest;
        float weight = Mth.clamp((anim.seconds() - at) / BLEND, 0, 1);
        return rest + (anim.value("glow", at) - rest) * weight;
    }

    @Override
    public void render(NpcEntity entity, float entityYaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        NpcAssets.Model model = NpcAssets.model(entity.kind());
        if (model == null) return;
        // what plays and how far into it we are; and what played before, to ease out of it
        String kind = entity.kind();
        int now = (int) entity.level().getGameTime();
        if (!entity.act().equals(entity.drawnAct) || entity.actStart() != entity.drawnStart) {
            entity.fromAct = entity.drawnAct;
            entity.fromStart = entity.drawnStart;
            entity.drawnAct = entity.act();
            entity.drawnStart = entity.actStart();
            entity.changed = now;
        }
        NpcAssets.Anim rest = NpcAssets.anim(kind, "rest");
        NpcAssets.Anim anim = animOf(kind, entity.drawnAct);
        float at = entity.actSeconds(partialTick);
        if (anim != null && (at < 0 || at > anim.seconds())) anim = null;
        NpcAssets.Anim from = animOf(kind, entity.fromAct);
        float fromAt = (now - entity.fromStart + partialTick) / 20f;
        if (from != null && (fromAt < 0 || fromAt > from.seconds())) from = null;
        float cross = Mth.clamp((now - entity.changed + partialTick) / 20f / BLEND, 0, 1);
        cross = cross * cross * (3 - 2 * cross);
        if (cross >= 1) from = null;
        float clock = (entity.tickCount + partialTick) / 20f;
        look(entity, anim != null);

        int n = model.bones().size();
        Matrix3f[] turn = new Matrix3f[n];
        Vector3f[] origin = new Vector3f[n];
        int[] trunk = new int[n];           // whose way an upright bone below this one faces: the body's, or the whole figure's
        float[] a = new float[3], r = new float[3], move = new float[3], size = new float[3], a0 = new float[3], move0 = new float[3], size0 = new float[3];
        for (int i = 0; i < n; i++) {
            NpcAssets.Bone bone = model.bones().get(i);
            r[0] = r[1] = r[2] = 0;
            if (rest != null && rest.rots().containsKey(i)) NpcAssets.Anim.sample(rest.rots().get(i), 0, r);
            sample(anim, at, i, r, a, move, size);
            if (cross < 1) {
                sample(from, fromAt, i, r, a0, move0, size0);
                for (int c = 0; c < 3; c++) {
                    a[c] = a0[c] + (a[c] - a0[c]) * cross;
                    move[c] = move0[c] + (move[c] - move0[c]) * cross;
                    size[c] = size0[c] + (size[c] - size0[c]) * cross;
                }
            }
            if (bone.sway() != null) {
                for (int c = 0; c < 3; c++) {
                    float[] s = bone.sway()[c];
                    if (s != null) a[c] += s[0] + s[1] * Mth.sin(clock * s[2] + s[3]);
                }
            }
            if (bone.name().equals("head")) {
                // the look comes on top of how the head stands, but the head as a whole stays within the neck's reach of the body
                a[1] += reach(bone.rest()[1] + a[1], entity.lookTurn, -TURN, TURN);
                a[0] += reach(bone.rest()[0] + a[0], entity.lookNod, -NOD_UP, NOD_DOWN);
            }
            Matrix3f local = rot(bone.rest()[0] + a[0], bone.rest()[1] + a[1], bone.rest()[2] + a[2]).scale(size[0], size[1], size[2]);
            if (bone.parent() < 0) {
                turn[i] = local;
                origin[i] = new Vector3f(bone.pivot()[0] + move[0], bone.pivot()[1] + move[1], bone.pivot()[2] + move[2]);
                trunk[i] = i;
                continue;
            }
            NpcAssets.Bone parent = model.bones().get(bone.parent());
            Vector3f off = new Vector3f(bone.pivot()[0] - parent.pivot()[0] + move[0], bone.pivot()[1] - parent.pivot()[1] + move[1], bone.pivot()[2] - parent.pivot()[2] + move[2]);
            origin[i] = turn[bone.parent()].transform(off).add(origin[bone.parent()]);
            trunk[i] = bone.name().equals("body") ? i : trunk[bone.parent()];
            if (bone.upright() != null) {
                // level in the world as the model says, facing the way the body faces: it turns with her, it does not bend with her or with the arm that holds it
                turn[i] = rot(0, heading(turn[trunk[bone.parent()]]), 0).mul(rot(bone.upright()[0], bone.upright()[1], bone.upright()[2])).mul(local);
            } else {
                turn[i] = new Matrix3f(turn[bone.parent()]).mul(local);
            }
        }

        String blink = anim == null ? blink(entity, clock) : null;
        float restGlow = rest == null ? 0 : rest.value("glow", 0);
        float shine = glow(anim, at, restGlow);
        if (cross < 1) shine = glow(from, fromAt, restGlow) + (shine - glow(from, fromAt, restGlow)) * cross;
        NpcAssets.Line said = saying(entity, partialTick);
        String mouth = said == null ? null : said.mouthAt(((int) entity.level().getGameTime() - entity.sayStart() + partialTick) / 20f);

        pose.pushPose();
        float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.scale(1 / 16f, 1 / 16f, -1 / 16f);
        PoseStack.Pose last = pose.last();
        boolean[] shown = new boolean[model.cubes().size()];
        for (int k = 0; k < shown.length; k++) {
            NpcAssets.Cube cube = model.cubes().get(k);
            // while a phrase is said over what plays, the mouth is the phrase's
            String which = said != null && "mouth".equals(cube.group()) ? mouth : anim != null ? anim.shown(cube.group(), at) : "eyes".equals(cube.group()) ? blink : null;
            shown[k] = cube.group() == null || cube.name().equals(which);
        }
        // what the world lights, then what gives light, then the lights' own shine over it
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(model.texture()));
        for (int k = 0; k < shown.length; k++) {
            NpcAssets.Cube cube = model.cubes().get(k);
            if (shown[k] && !cube.glow()) box(out, last, model, cube, turn, origin, light, 0xFFFFFFFF);
        }
        out = buffers.getBuffer(NeoForgeRenderTypes.getUnlitTranslucent(model.texture()));
        for (int k = 0; k < shown.length; k++) {
            NpcAssets.Cube cube = model.cubes().get(k);
            if (shown[k] && cube.glow()) box(out, last, model, cube, turn, origin, LightTexture.FULL_BRIGHT, 0xFFFFFFFF);
        }
        float[][] halo = new float[n][];    // per light: the middle of its boxes that shine now (model units), and how many
        if (shine > 0.005f && !model.light().isEmpty()) {
            int extra = Mth.clamp(Math.round(255 * BRIGHTER * shine), 0, 255);
            out = buffers.getBuffer(BRIGHT.apply(model.texture()));
            for (int k = 0; k < shown.length; k++) {
                NpcAssets.Cube cube = model.cubes().get(k);
                if (!shown[k] || !cube.glow() || !model.light().containsKey(cube.bone())) continue;
                box(out, last, model, cube, turn, origin, LightTexture.FULL_BRIGHT, 0xFF000000 | extra << 16 | extra << 8 | extra);
                float[] h = halo[cube.bone()] == null ? halo[cube.bone()] = new float[4] : halo[cube.bone()];
                NpcAssets.Bone bone = model.bones().get(cube.bone());
                Vector3f mid = turn[cube.bone()].transform(new Vector3f(cube.from()[0] + cube.size()[0] / 2 - bone.pivot()[0], cube.from()[1] + cube.size()[1] / 2 - bone.pivot()[1],
                        cube.from()[2] + cube.size()[2] / 2 - bone.pivot()[2])).add(origin[cube.bone()]);
                h[0] += mid.x;
                h[1] += mid.y;
                h[2] += mid.z;
                h[3]++;
            }
        }
        pose.popPose();
        if (shine > 0.005f) {
            Quaternionf facing = new Quaternionf().rotationY(-yaw * Mth.DEG_TO_RAD);
            Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(entity.getPosition(partialTick));
            out = null;
            for (int b = 0; b < n; b++) {
                if (halo[b] == null) continue;
                if (out == null) out = buffers.getBuffer(HALO_TYPE.apply(NpcAssets.halo()));
                float[] h = halo[b];
                Vector3f at3 = facing.transform(new Vector3f(h[0] / h[3] / 16, h[1] / h[3] / 16, -h[2] / h[3] / 16));
                shed(out, pose.last(), at3, eye, model.light().get(b), shine);
            }
        }
        super.render(entity, entityYaw, partialTick, pose, buffers, light);
    }

    /** One box: its six faces, placed by its bone. */
    private static void box(VertexConsumer out, PoseStack.Pose last, NpcAssets.Model model, NpcAssets.Cube cube, Matrix3f[] turn, Vector3f[] origin, int light, int colour) {
        NpcAssets.Bone bone = model.bones().get(cube.bone());
        float sheet = model.textureSize();
        Vector3f p = new Vector3f(), normal = new Vector3f();
        for (int f = 0; f < 6; f++) {
            float[] uv = cube.uv()[f];
            turn[cube.bone()].transform(normal.set(NORMALS[f][0], NORMALS[f][1], NORMALS[f][2]));
            if (normal.lengthSquared() < 1e-8f) continue;        // a bone drawn at no size
            normal.normalize();
            for (int k = 0; k < 4; k++) {
                int[] c = CORNERS[f][k];
                p.set(cube.from()[0] + c[0] * cube.size()[0] - bone.pivot()[0], cube.from()[1] + c[1] * cube.size()[1] - bone.pivot()[1], cube.from()[2] + c[2] * cube.size()[2] - bone.pivot()[2]);
                turn[cube.bone()].transform(p).add(origin[cube.bone()]);
                float u = (uv[0] + (k == 1 || k == 2 ? uv[2] : 0)) / sheet, v = (uv[1] + (k >= 2 ? uv[3] : 0)) / sheet;
                out.addVertex(last, p.x, p.y, p.z).setColor(colour).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, normal.x, normal.y, normal.z);
            }
        }
    }

    /**
     * The light round a light, as fast.py lays it over its pictures: a disc facing the eye, its colour falling off to its rim and
     * stronger with the glow. It is brought half its size towards the eye, so it lies over the figure round the light as well.
     */
    private void shed(VertexConsumer out, PoseStack.Pose last, Vector3f at, Vec3 eye, float[] rgb, float shine) {
        Vector3f towards = new Vector3f((float) eye.x - at.x, (float) eye.y - at.y, (float) eye.z - at.z);
        float far = towards.length();
        if (far < 0.3f) return;
        at.add(towards.mul(Math.min(HALO, far - 0.25f) / far));
        Quaternionf face = entityRenderDispatcher.cameraOrientation();
        float k = HALO_STRENGTH * Mth.clamp(shine, 0, 1);
        int colour = Mth.clamp(Math.round(255 * HALO_COVER * k), 0, 255) << 24 | Mth.clamp(Math.round(255 * rgb[0] * k), 0, 255) << 16
                | Mth.clamp(Math.round(255 * rgb[1] * k), 0, 255) << 8 | Mth.clamp(Math.round(255 * rgb[2] * k), 0, 255);
        float[][] corners = {{-1, 1, 0, 0}, {1, 1, 1, 0}, {1, -1, 1, 1}, {-1, -1, 0, 1}};
        for (float[] c : corners) {
            Vector3f p = face.transform(new Vector3f(c[0] * HALO, c[1] * HALO, 0)).add(at);
            out.addVertex(last, p.x, p.y, p.z).setColor(colour).setUv(c[2], c[3]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(last, 0, 1, 0);
        }
    }

    /** The line the figure says over what it does, while its voice lasts; null if none. */
    private static NpcAssets.Line saying(NpcEntity entity, float partialTick) {
        if (entity.said().isEmpty()) return null;
        NpcAssets.Lines lines = NpcAssets.lines(entity.kind());
        NpcAssets.Line line = lines == null ? null : lines.lines().get(entity.said());
        if (line == null || line.animation() != null) return null;
        float at = ((int) entity.level().getGameTime() - entity.sayStart() + partialTick) / 20f;
        return at >= 0 && at <= line.end() + 0.2f ? line : null;
    }

    /** At rest she blinks now and then: a tenth of a second every few seconds, at her own beat. */
    private static String blink(NpcEntity entity, float clock) {
        float beat = (clock + (entity.getId() % 7) * 0.9f) % 4.3f;
        return beat < 0.12f || (beat > 0.35f && beat < 0.45f && entity.getId() % 2 == 0) ? "eyes_shut" : null;
    }

    /** Eases the head towards whoever looks at her from near by, as far as a neck turns. */
    private static void look(NpcEntity entity, boolean busy) {
        Minecraft mc = Minecraft.getInstance();
        float turn = 0, nod = 0;
        if (mc.gameRenderer != null && mc.player != null) {
            Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
            double dx = eye.x - entity.getX(), dy = eye.y - (entity.getY() + 1.75), dz = eye.z - entity.getZ();
            double flat = Math.sqrt(dx * dx + dz * dz);
            if (flat < 10 && flat > 0.3) {
                float towards = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
                turn = Mth.clamp(-Mth.wrapDegrees(towards - entity.getYRot()), -TURN, TURN);
                nod = Mth.clamp(-(float) (Mth.atan2(dy, flat) * Mth.RAD_TO_DEG), -NOD_UP, NOD_DOWN);
                if (busy) {
                    turn *= 0.4f;
                    nod *= 0.4f;
                }
            }
        }
        float k = Math.min(1f, mc.getTimer().getRealtimeDeltaTicks() * 0.18f);
        entity.lookTurn += (turn - entity.lookTurn) * k;
        entity.lookNod += (nod - entity.lookNod) * k;
    }
}
