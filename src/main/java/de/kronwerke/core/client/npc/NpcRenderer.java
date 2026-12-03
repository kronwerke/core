package de.kronwerke.core.client.npc;

import org.joml.Matrix3f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import de.kronwerke.core.npc.NpcEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Draws a villager: every box of its model, placed by its bones. A bone's turn is the sum of
 * its rest, the animation that plays, what never stops swaying, and for the head a look at
 * whoever stands near. The sums and the order of the turns are those of tools/npc/anim.py, so
 * a preview drawn there and the figure here stand the same.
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
    private static final float BLEND = 0.3f;        // seconds over which an animation eases in from rest and out to it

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

    @Override
    public void render(NpcEntity entity, float entityYaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        NpcAssets.Model model = NpcAssets.model(entity.kind());
        if (model == null) return;
        // what plays, and how far into it we are
        NpcAssets.Anim rest = NpcAssets.anim(entity.kind(), "rest");
        NpcAssets.Anim anim = null;
        String act = entity.act();
        float at = entity.actSeconds(partialTick);
        if (act.startsWith("line:")) {
            NpcAssets.Lines lines = NpcAssets.lines(entity.kind());
            NpcAssets.Line line = lines == null ? null : lines.lines().get(act.substring(5));
            if (line != null) anim = NpcAssets.anim(entity.kind(), line.animation());
        } else if (act.startsWith("anim:")) {
            anim = NpcAssets.anim(entity.kind(), act.substring(5));
        }
        if (anim != null && (at < 0 || at > anim.seconds())) anim = null;
        float weight = anim == null ? 0 : Mth.clamp(Math.min(at, anim.seconds() - at) / BLEND, 0, 1);
        float clock = (entity.tickCount + partialTick) / 20f;
        look(entity, anim != null);

        int n = model.bones().size();
        Matrix3f[] turn = new Matrix3f[n];
        Vector3f[] origin = new Vector3f[n];
        float[] a = new float[3], r = new float[3], move = new float[3];
        for (int i = 0; i < n; i++) {
            NpcAssets.Bone bone = model.bones().get(i);
            r[0] = r[1] = r[2] = 0;
            if (rest != null && rest.rots().containsKey(i)) NpcAssets.Anim.sample(rest.rots().get(i), 0, r);
            a[0] = r[0];
            a[1] = r[1];
            a[2] = r[2];
            move[0] = move[1] = move[2] = 0;
            if (anim != null) {
                float[][] track = anim.rots().get(i);
                if (track != null) {
                    NpcAssets.Anim.sample(track, at * anim.rate(), a);
                    for (int c = 0; c < 3; c++) a[c] = r[c] + (a[c] - r[c]) * weight;
                }
                float[][] moved = anim.moves().get(i);
                if (moved != null) {
                    NpcAssets.Anim.sample(moved, at * anim.rate(), move);
                    for (int c = 0; c < 3; c++) move[c] *= weight;
                }
            }
            if (bone.sway() != null) {
                for (int c = 0; c < 3; c++) {
                    float[] s = bone.sway()[c];
                    if (s != null) a[c] += s[0] + s[1] * Mth.sin(clock * s[2] + s[3]);
                }
            }
            if (bone.name().equals("head")) {
                a[0] += entity.lookNod;
                a[1] += entity.lookTurn;
            }
            Matrix3f local = rot(bone.rest()[0] + a[0], bone.rest()[1] + a[1], bone.rest()[2] + a[2]);
            if (bone.parent() < 0) {
                turn[i] = local;
                origin[i] = new Vector3f(bone.pivot()[0] + move[0], bone.pivot()[1] + move[1], bone.pivot()[2] + move[2]);
                continue;
            }
            NpcAssets.Bone parent = model.bones().get(bone.parent());
            Vector3f off = new Vector3f(bone.pivot()[0] - parent.pivot()[0] + move[0], bone.pivot()[1] - parent.pivot()[1] + move[1], bone.pivot()[2] - parent.pivot()[2] + move[2]);
            origin[i] = turn[bone.parent()].transform(off).add(origin[bone.parent()]);
            if (bone.upright() != null) {
                turn[i] = new Matrix3f(turn[0]).mul(rot(bone.upright()[0], bone.upright()[1], bone.upright()[2])).mul(local);
            } else {
                turn[i] = new Matrix3f(turn[bone.parent()]).mul(local);
            }
        }

        String eyes = anim == null ? blink(entity, clock) : anim.shown("eyes", at);
        String mouth = anim == null ? null : anim.shown("mouth", at);

        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-Mth.lerp(partialTick, entity.yRotO, entity.getYRot())));
        pose.scale(1 / 16f, 1 / 16f, -1 / 16f);
        PoseStack.Pose last = pose.last();
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(model.texture()));
        float size = model.textureSize();
        Vector3f p = new Vector3f(), normal = new Vector3f();
        for (NpcAssets.Cube cube : model.cubes()) {
            if (cube.group() != null && !cube.name().equals(cube.group().equals("eyes") ? eyes : mouth)) continue;
            NpcAssets.Bone bone = model.bones().get(cube.bone());
            int lit = cube.glow() ? LightTexture.FULL_BRIGHT : light;
            for (int f = 0; f < 6; f++) {
                float[] uv = cube.uv()[f];
                turn[cube.bone()].transform(normal.set(NORMALS[f][0], NORMALS[f][1], NORMALS[f][2]));
                for (int k = 0; k < 4; k++) {
                    int[] c = CORNERS[f][k];
                    p.set(cube.from()[0] + c[0] * cube.size()[0] - bone.pivot()[0], cube.from()[1] + c[1] * cube.size()[1] - bone.pivot()[1], cube.from()[2] + c[2] * cube.size()[2] - bone.pivot()[2]);
                    turn[cube.bone()].transform(p).add(origin[cube.bone()]);
                    float u = (uv[0] + (k == 1 || k == 2 ? uv[2] : 0)) / size, v = (uv[1] + (k >= 2 ? uv[3] : 0)) / size;
                    out.addVertex(last, p.x, p.y, p.z).setColor(0xFFFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(lit).setNormal(last, normal.x, normal.y, normal.z);
                }
            }
        }
        pose.popPose();
        super.render(entity, entityYaw, partialTick, pose, buffers, light);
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
                turn = Mth.clamp(-Mth.wrapDegrees(towards - entity.getYRot()), -60, 60);
                nod = Mth.clamp(-(float) (Mth.atan2(dy, flat) * Mth.RAD_TO_DEG), -28, 22);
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
