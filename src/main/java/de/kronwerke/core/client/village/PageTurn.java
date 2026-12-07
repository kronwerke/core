package de.kronwerke.core.client.village;

import org.joml.Matrix4f;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;

import de.kronwerke.core.KronwerkeCore;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;

/**
 * A page of the journal turning over, as the drafts' clip shows it (tools/ui/motion.py, turn):
 * the page lifts at its free edge, stands up over the fold and lies down on the other side,
 * its back being the next spread's page. Forward the right page turns to the left, back the
 * left page to the right.
 *
 * Both faces of the turning page are drawn first into pictures of their own, one texel to a
 * GUI pixel (paper, fold and writing, items included). The page is then laid down column by
 * column: each GUI column of it takes one column of its picture, nearer the fold or nearer the
 * edge as the page stands, and its free edge grows a little towards the eye by repeating whole
 * rows. So every pixel the turn shows is a whole GUI pixel of the page, at any GUI scale.
 * While it stands up the page darkens in the 4x4 Bayer dither of the book's sprites, and it
 * throws a flat shadow onto the page it uncovers.
 */
final class PageTurn {
    /** How long a turn takes; -Dkronwerke.journal.turn=<ms> slows it down to look at it picture by picture. */
    static final long MILLIS = Math.max(1, Long.getLong("kronwerke.journal.turn", 420));
    private static final ResourceLocation DITHER = ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "textures/gui/journal/dither.png");

    final JournalPages.Spread from, to;
    final boolean forward;
    private final long start = Util.getMillis();

    PageTurn(JournalPages.Spread from, JournalPages.Spread to, boolean forward) {
        this.from = from;
        this.to = to;
        this.forward = forward;
    }

    float progress() {
        return Math.min(1f, (Util.getMillis() - start) / (float) MILLIS);
    }

    boolean over() {
        return progress() >= 1f;
    }

    /** The two pictures a turn draws its page from; kept by the screen and let go when it closes. */
    static final class Faces {
        private TextureTarget front, back;

        private static TextureTarget fit(TextureTarget t, int w, int h) {
            if (t == null) return new TextureTarget(w, h, true, Minecraft.ON_OSX);
            if (t.width != w || t.height != h) t.resize(w, h, Minecraft.ON_OSX);
            return t;
        }

        void close() {
            if (front != null) front.destroyBuffers();
            if (back != null) back.destroyBuffers();
            front = back = null;
        }
    }

    /** Draws the faces of the turning page into their pictures. Called before anything else of the frame is drawn. */
    void paint(GuiGraphics g, Faces faces, JournalBook book, Font font, ClientVillage.View view) {
        int ph = book.py1 - book.py0;
        faces.front = Faces.fit(faces.front, forward ? book.px1 - book.spine : book.spine - book.px0, ph);
        faces.back = Faces.fit(faces.back, forward ? book.spine - book.px0 : book.px1 - book.spine, ph);
        side(g, faces.front, book, font, view, forward, from);
        side(g, faces.back, book, font, view, !forward, to);
    }

    private static void side(GuiGraphics g, TextureTarget t, JournalBook book, Font font, ClientVillage.View view, boolean right, JournalPages.Spread s) {
        int ox = right ? book.spine : book.px0, oy = book.py0;
        g.flush();
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        t.setClearColor(0, 0, 0, 0);
        t.clear(Minecraft.ON_OSX);
        t.bindWrite(true);
        // the picture's pixels are the page's GUI pixels: what lies beside the page falls outside it
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(ox, ox + t.width, oy + t.height, oy, 1000f, net.neoforged.neoforge.client.ClientHooks.getGuiFarPlane()),
                VertexSorting.ORTHOGRAPHIC_Z);
        book.pages(g);
        JournalPages pages = new JournalPages(font, book, view, JournalPages.picture(ox, oy, t.height), 0, 0, false);
        if (right) pages.right(g, s);
        else pages.left(g, s);
        g.flush();
        RenderSystem.setProjectionMatrix(projection, sorting);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    /** Lays the turning page over the book as it stands at this moment. */
    void draw(GuiGraphics g, Faces faces, JournalBook book) {
        if (faces.front == null || faces.back == null) return;
        float s = progress();
        double c = Math.cos(Math.PI * s), lift = Math.sin(Math.PI * s);
        int spine = book.spine, px0 = book.px0, px1 = book.px1, py0 = book.py0, py1 = book.py1;
        int width = (int) Math.round(Math.abs((px1 - spine) * c));
        if (width < 1) return;
        boolean front = c >= 0;
        // the side of the fold the page lies on now: its front lies where it came from, its back where it goes
        int side = (front == forward) ? 1 : -1;
        TextureTarget pic = front ? faces.front : faces.back;
        // a left page's picture has the fold at its right edge, so it is read from the right
        boolean fromRight = side < 0;
        int ph = py1 - py0, tw = pic.width, th = pic.height;
        g.flush();
        Matrix4f m = g.pose().last().pose();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // the shadow the lifted page throws on the page it uncovers
        int sh = (int) (6 + 10 * lift);
        BufferBuilder shade = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int k = 0; k < sh; k++) {
            int xx = side > 0 ? spine + width + k : spine - width - 1 - k;
            if (side > 0 ? xx >= px1 : xx <= px0) continue;
            quad(shade, m, xx, py0, xx + 1, py1 - 4, 0, 0, 0, 0.28f * (1 - k / (float) sh));
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        draw(shade);

        // the page, a column at a time; the Tesselator has one buffer, so each batch is built and drawn before the next begins
        int[] tops = new int[width], heights = new int[width], levels = new int[width];
        BufferBuilder page = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        for (int i = 0; i < width; i++) {
            double u = (i + 0.5) / width;                            // 0 at the fold, 1 at the free edge
            int col = Math.min(tw - 1, (int) (u * tw));
            if (fromRight) col = tw - 1 - col;
            int xx = side > 0 ? spine + i : spine - 1 - i;
            // the free edge comes up towards the eye, so the page grows there: by whole rows
            double grow = 1 + 0.07 * lift * u;
            int hh = (int) Math.round(ph * grow);
            int top = py0 - Math.floorDiv(hh - ph, 2) - (int) (3 * lift * u);
            tops[i] = top;
            heights[i] = hh;
            int r0 = 0, src0 = row(0, grow, ph);
            for (int r = 1; r <= hh; r++) {
                int src = r < hh ? row(r, grow, ph) : -1;
                if (src != src0 + (r - r0)) {
                    float v0 = 1f - src0 / (float) th, v1 = 1f - (src0 + r - r0) / (float) th;
                    texQuad(page, m, xx, top + r0, xx + 1, top + r, col / (float) tw, v0, (col + 1) / (float) tw, v1);
                    r0 = r;
                    src0 = src;
                }
            }
            // it darkens as it stands up, most near the fold: n of every 16 pixels, in the dither
            double d = (1 - Math.abs(c)) * 0.32 + (1 - u) * 0.12;
            levels[i] = Math.max(0, Math.min(16, (int) Math.ceil(d * 2.2 * 16 - 0.5)));
        }
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, pic.getColorTextureId());
        draw(page);
        BufferBuilder dark = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        for (int i = 0; i < width; i++) {
            if (levels[i] == 0) continue;
            int xx = side > 0 ? spine + i : spine - 1 - i;
            float du = (levels[i] * 4 + Math.floorMod(xx, 4)) / 68f;
            texQuad(dark, m, xx, tops[i], xx + 1, tops[i] + heights[i], du, tops[i] / 4f, du + 1 / 68f, (tops[i] + heights[i]) / 4f);
        }
        RenderSystem.setShaderTexture(0, DITHER);
        draw(dark);

        // its top and bottom edge, and the free edge itself
        BufferBuilder edges = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < width; i++) {
            int xx = side > 0 ? spine + i : spine - 1 - i;
            int paper4 = JournalBook.PAPER[4], paper5 = JournalBook.PAPER[5];
            if (i == width - 1) {
                colour(edges, m, xx, tops[i], xx + 1, tops[i] + heights[i], paper5);
            } else {
                colour(edges, m, xx, tops[i], xx + 1, tops[i] + 1, paper4);
                colour(edges, m, xx, tops[i] + heights[i] - 1, xx + 1, tops[i] + heights[i], paper5);
            }
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        draw(edges);
        RenderSystem.enableDepthTest();
    }

    /** The page's row that a row of the grown column shows. */
    private static int row(int r, double grow, int ph) {
        return Math.max(0, Math.min(ph - 1, (int) ((r + 0.5) / grow)));
    }

    private static void draw(BufferBuilder b) {
        MeshData mesh = b.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
    }

    private static void quad(BufferBuilder b, Matrix4f m, int x0, int y0, int x1, int y1, float r, float g, float bl, float a) {
        b.addVertex(m, x0, y0, 0).setColor(r, g, bl, a);
        b.addVertex(m, x0, y1, 0).setColor(r, g, bl, a);
        b.addVertex(m, x1, y1, 0).setColor(r, g, bl, a);
        b.addVertex(m, x1, y0, 0).setColor(r, g, bl, a);
    }

    private static void colour(BufferBuilder b, Matrix4f m, int x0, int y0, int x1, int y1, int argb) {
        quad(b, m, x0, y0, x1, y1, ((argb >> 16) & 255) / 255f, ((argb >> 8) & 255) / 255f, (argb & 255) / 255f, 1f);
    }

    private static void texQuad(BufferBuilder b, Matrix4f m, int x0, int y0, int x1, int y1, float u0, float v0, float u1, float v1) {
        b.addVertex(m, x0, y0, 0).setUv(u0, v0);
        b.addVertex(m, x0, y1, 0).setUv(u0, v1);
        b.addVertex(m, x1, y1, 0).setUv(u1, v1);
        b.addVertex(m, x1, y0, 0).setUv(u1, v0);
    }
}
