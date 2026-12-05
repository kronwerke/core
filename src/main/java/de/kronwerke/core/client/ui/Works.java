package de.kronwerke.core.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import de.kronwerke.core.KronwerkeCore;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;

/**
 * The parts of the Kronwerke cabinet ("Schaltwerk"): walnut with brass strips, snow on top and
 * icicles below, enamel signs, paper, gauges, levers and switches. The sprites under
 * textures/gui/sprites/works are painted by tools/ui (works.py, written by worksassets.py), one
 * texel per GUI pixel, so everything here is drawn at whole GUI pixels and never scaled.
 *
 * <p>Writing sits in dark ink on paper and enamel, or in cream with the game's shadow on the wood.
 * Moving parts step at ten pictures a second, the pace of the pack's menu animations.
 */
public final class Works {
    /** The frame of the cabinet round its board, and the beam of the header and the rail at the bottom. */
    public static final int FRAME = 14, BEAM = 32, RAIL = 28;

    // brass, light to dark, and the dark of every outline
    public static final int[] BRASS = {0xFFfff3c4, 0xFFf7dc86, 0xFFe5b451, 0xFFb98530, 0xFF8a5a24, 0xFF5c3a1e};
    public static final int[] REDS = {0xFFa8404a, 0xFF86303e, 0xFF662536, 0xFF4a1c2c};
    public static final int DARK = 0xFF15121f, CREAM = 0xFFf2ede3;
    public static final int[] PAPER = {0xFFf6ecd3, 0xFFefe2c3, 0xFFe6d4ae, 0xFFd6bf92, 0xFFbfa373, 0xFF987a4e, 0xFF6e5434};
    /** Ink on paper and enamel: text, a second line, faded notes, red headings, green for what is done, blue for the reader. */
    public static final int INK = 0xFF33231a, INK2 = 0xFF5a4230, INK_FADE = 0xFF8a6c50, INK_RED = 0xFF962f22, INK_GREEN = 0xFF3f6a2f, INK_BLUE = 0xFF2c5784;
    /** Letters cut into brass. */
    public static final int ENGRAVE = 0xFF3b2410;
    public static final int[] WOOD = {0xFFa37650, 0xFF83593a, 0xFF684429, 0xFF51331f, 0xFF3b2417, 0xFF271810};
    public static final int[] ENAMEL = {0xFFf4efe2, 0xFFddd5c2, 0xFFb8ae98};
    public static final int[] IRON = {0xFFc9cfd6, 0xFF9aa3ae, 0xFF6f7884, 0xFF4b525d, 0xFF30353e, 0xFF1c2027};
    public static final int[] ICE = {0xFFffffff, 0xFFe4f3ff, 0xFFb8dcf5, 0xFF86bde6, 0xFF5a93c8, 0xFF3d6a9c};
    public static final int[] GLOW = {0xFFfff8dc, 0xFFfde9ae, 0xFFf9c860, 0xFFf08a3c};
    public static final int[] WASH_BRASS = {0xFFf2c35a, 0xFFd99a35, 0xFFa8701f};
    /** Writing on the wood: headings, plain text, quieter text, faint text, done, locked. */
    public static final int ON_WOOD_HEAD = GLOW[1], ON_WOOD = CREAM, ON_WOOD_SOFT = ENAMEL[2], ON_WOOD_FAINT = 0xFF9a8a74, DONE = 0xFF9ee07f, LOCKED = ICE[2];
    /** A piece's weight on a delivery note. */
    public static final int WEIGHT = 0xFFa8701f;

    public static final ResourceLocation CABINET = sprite("cabinet"), PLANKS = sprite("planks"), RECESS = sprite("recess"), BEAM_SPRITE = sprite("beam"),
            RAIL_SPRITE = sprite("rail"), NAMEPLATE = sprite("nameplate"), CROWN = sprite("crown"), SNOW = sprite("snow"), ICICLES = sprite("icicles"),
            ENAMEL_SIGN = sprite("enamel"), ENAMEL_LIT = sprite("enamel_lit"), SHEET = sprite("sheet"), TACK = sprite("tack"), SLOT = sprite("slot"),
            BAR_FRAME = sprite("bar_frame"), BAR_BRASS = sprite("bar_brass"), BAR_GREEN = sprite("bar_green"), RULE_LINE = sprite("rule_line"),
            RULE_KNOT = sprite("rule_knot");
    /** The icicle strip is this wide; a frozen stretch of pipe takes its own part of it. */
    public static final int ICICLES_W = 256;

    private static final long SLOW = Math.max(1, Long.getLong("kronwerke.uiSlow", 1L));

    private Works() {
    }

    public static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "works/" + name);
    }

    /**
     * Draws a sprite with blending on. GuiGraphics.blitSprite leaves the blend state as it finds
     * it, and an item drawn before turns it off: then a see-through shadow or glow comes out as
     * a solid dark patch.
     */
    public static void blit(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blitSprite(sprite, x, y, w, h);
    }

    /** Part of a sprite, from u, v of its texW by texH, w by h at x, y. */
    public static void blit(GuiGraphics g, ResourceLocation sprite, int texW, int texH, int u, int v, int x, int y, int w, int h) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blitSprite(sprite, texW, texH, u, v, x, y, w, h);
    }

    /**
     * The cabinet's clock: tenths of a second since the game started. Every moving part steps on
     * it. -Dkronwerke.uiSlow=N runs it N times slower, to film the motion on a slow test machine.
     */
    public static long frame() {
        return Util.getMillis() / (100 * SLOW);
    }

    /** Milliseconds as the cabinet's clock counts them (slowed down with it). */
    public static long millis() {
        return Util.getMillis() / SLOW;
    }

    public static int mix(int a, int b, double t) {
        int ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
        int br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
        return (a & 0xFF000000) | ((int) Math.round(ar + (br - ar) * t) << 16) | ((int) Math.round(ag + (bg - ag) * t) << 8) | (int) Math.round(ab + (bb - ab) * t);
    }

    // ---- writing ---------------------------------------------------------------------------

    /** Text on the wood: in its colour with the game's shadow. */
    public static int onWood(GuiGraphics g, Font font, String s, int x, int y, int colour) {
        return g.drawString(font, s, x, y, colour, true);
    }

    /** Text in ink, on paper or enamel: no shadow. */
    public static int ink(GuiGraphics g, Font font, String s, int x, int y, int colour) {
        return g.drawString(font, s, x, y, colour, false);
    }

    public static Component bold(String s) {
        return Component.literal(s).withStyle(Style.EMPTY.withBold(true));
    }

    public static int boldWidth(Font font, String s) {
        return font.width(bold(s));
    }

    /** The text cut to width as it is in bold, with three dots when it had to be cut. */
    public static String fitBold(Font font, String s, int width) {
        if (boldWidth(font, s) <= width) return s;
        int n = s.length();
        while (n > 0 && boldWidth(font, s.substring(0, n) + "...") > width) n--;
        return s.substring(0, n) + "...";
    }

    // ---- the cabinet -----------------------------------------------------------------------

    /**
     * The cabinet at x, y, w by h: its shadow on the world, the planks of its back wall, the
     * walnut frame with the brass strip, snow lying on top and icicles hanging below.
     */
    public static void cabinet(GuiGraphics g, int x, int y, int w, int h) {
        // a hard shadow, flat and see-through, its corners cut
        g.fill(x + 4, y + 4, x + w + 2, y + h + 4, 0x6E08060C);
        g.fill(x + 3, y + 5, x + w + 3, y + h + 3, 0x6E08060C);
        blit(g, PLANKS, x + FRAME, y + FRAME, w - 2 * FRAME, h - 2 * FRAME);
        blit(g, CABINET, x, y, w, h);
        blit(g, SNOW, x + 3, y - 5, w - 6, 6);
        blit(g, ICICLES, x + 12, y + h, w - 24, 10);
    }

    /** The header's beam across the board. */
    public static void beam(GuiGraphics g, int x0, int y, int x1, int h) {
        blit(g, BEAM_SPRITE, x0, y, x1 - x0, h);
    }

    /** The bottom rail the ways out hang on, its top edge brass. */
    public static void rail(GuiGraphics g, int x0, int y, int x1, int h) {
        blit(g, RAIL_SPRITE, x0, y, x1 - x0, h);
    }

    /** A brass line on the wood, with its dark edge below, to set parts of a board apart. */
    public static void brassRule(GuiGraphics g, int x0, int y, int x1) {
        g.fill(x0, y, x1, y + 1, BRASS[3]);
        g.fill(x0, y + 1, x1, y + 2, DARK);
    }

    /** The shade the header throws on the board below it. */
    public static void underBeam(GuiGraphics g, int x0, int y, int x1) {
        g.fill(x0, y, x1, y + 2, 0x5A000000);
    }

    /** The name plate's width: with its name, or the crown alone. */
    public static int nameplateWidth(Font font, boolean withName) {
        return withName ? boldWidth(font, "KRONWERKE") + 32 : 26;
    }

    /** The brass name plate with the crown and, where there is room, the works' name engraved. */
    public static void nameplate(GuiGraphics g, Font font, int x, int y, boolean withName) {
        int w = nameplateWidth(font, withName);
        blit(g, NAMEPLATE, x, y, w, 21);
        // the crown's middle on cx, its foot on the plate's lower edge; the sprite says how large it is
        int cx = withName ? x + 12 : x + 13, base = y + 16;
        var crown = Minecraft.getInstance().getGuiSprites().getSprite(CROWN).contents();
        blit(g, CROWN, cx - crown.width() / 2, base - crown.height(), crown.width(), crown.height());
        if (withName) g.drawString(font, bold("KRONWERKE"), x + 22, y + 7, ENGRAVE, false);
    }

    /** The red stop button, 17 by 17; its corner at x, y. */
    public static void stop(GuiGraphics g, int x, int y, boolean hover) {
        blit(g, sprite(hover ? "stop_hover" : "stop"), x, y, 17, 17);
    }

    /** A panel let into the back wall, for lists and fields on the wood. */
    public static void recess(GuiGraphics g, int x0, int y0, int x1, int y1) {
        blit(g, RECESS, x0, y0, x1 - x0, y1 - y0);
    }

    // ---- signs, lamps, levers ----------------------------------------------------------------

    /** An enamel sign, lit from behind when it is the chosen one. */
    public static void enamel(GuiGraphics g, int x, int y, int w, int h, boolean lit) {
        blit(g, lit ? ENAMEL_LIT : ENAMEL_SIGN, x, y, w, h);
    }

    /** A signal lamp, 9 by 9: off, amber, green or red. */
    public static void lamp(GuiGraphics g, String state, int x, int y) {
        blit(g, sprite("lamp_" + state), x, y, 9, 9);
    }

    /** A small tag on enamel with a lamp, for a word about the window in its header; returns its width. */
    public static int tag(GuiGraphics g, Font font, String text, int x, int y, String lamp) {
        int w = font.width(text) + 9 + (lamp == null ? 0 : 12);
        enamel(g, x, y, w, 14, false);
        if (lamp != null) lamp(g, lamp, x + 3, y + 2);
        ink(g, font, text, x + 3 + (lamp == null ? 1 : 12), y + 3, INK);
        return w;
    }

    public static int tagWidth(Font font, String text, boolean lamp) {
        return font.width(text) + 9 + (lamp ? 12 : 0);
    }

    /** A page lever, 13 by 28, its knob at step 0 (pushed back) to 4 (pulled). */
    public static void lever(GuiGraphics g, int x, int y, int step) {
        blit(g, sprite("lever_" + Math.max(0, Math.min(4, step))), x, y, 13, 28);
    }

    /** A toggle switch on its brass plate, 14 by 20. */
    public static void toggle(GuiGraphics g, int x, int y, boolean on) {
        blit(g, sprite(on ? "toggle_on" : "toggle_off"), x, y, 14, 20);
    }

    /** One of the 9 px ink signs, in a colour. */
    public static void glyph(GuiGraphics g, String name, int x, int y, int colour) {
        g.setColor(((colour >> 16) & 255) / 255f, ((colour >> 8) & 255) / 255f, (colour & 255) / 255f, 1f);
        blit(g, sprite("glyph_" + name), x, y, 9, 9);
        g.setColor(1f, 1f, 1f, 1f);
    }

    public static boolean hasGlyph(String name) {
        return switch (name) {
            case "book", "map", "chat", "globe", "head", "shield", "cog", "key", "help", "crown", "lock", "tick" -> true;
            default -> false;
        };
    }

    // ---- paper ---------------------------------------------------------------------------------

    /** A sheet of paper pinned to the wood with two brass tacks. */
    public static void sheet(GuiGraphics g, int x0, int y0, int x1, int y1) {
        blit(g, SHEET, x0, y0, x1 - x0, y1 - y0);
        blit(g, TACK, x0 + 4, y0 + 3, 6, 6);
        blit(g, TACK, x1 - 12, y0 + 3, 6, 6);
    }

    /** An ink line with a knot in the middle, under a heading. */
    public static void flourish(GuiGraphics g, int x0, int y, int x1) {
        if (x1 - x0 < 20) return;
        blit(g, RULE_LINE, x0, y, x1 - x0, 5);
        blit(g, RULE_KNOT, (x0 + x1) / 2 - 8, y, 16, 5);
    }

    /** A bar in an ink frame with a brass (or, when full, green) wash, h high. */
    public static void inkBar(GuiGraphics g, int x0, int y, int x1, double frac, boolean green, int h) {
        blit(g, BAR_FRAME, x0, y, x1 - x0, h);
        int fill = (int) Math.round((x1 - x0 - 2) * Math.max(0, Math.min(1, frac)));
        if (fill > 0) {
            blit(g, green ? BAR_GREEN : BAR_BRASS, x0 + 1, y + 1, fill, h - 2);
            if (fill < x1 - x0 - 2) g.fill(x0 + 1 + fill, y + 1, x0 + 2 + fill, y + h - 1, INK2);
        }
    }

    /** An item in a pencilled frame on paper; the frame is 18 by 18. */
    public static void slotItem(GuiGraphics g, String id, int x, int y) {
        blit(g, SLOT, x, y, 18, 18);
        g.renderItem(Ui.icon(id), x + 1, y + 1);
    }

    /** A ticket of thin card on the wood: cream, a perforated left end, its shadow; lit while the mouse is on it. */
    public static void ticket(GuiGraphics g, int x, int y, int w, int h, boolean hover) {
        g.fill(x + 2, y + 2, x + w + 1, y + h + 1, 0x6E0A0604);
        int base = hover ? mix(PAPER[0], GLOW[1], 0.5) : PAPER[0];
        // the corners rounded off by one pixel
        g.fill(x + 1, y, x + w - 1, y + h, PAPER[4]);
        g.fill(x, y + 1, x + w, y + h - 1, PAPER[4]);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, base);
        for (int yy = y + 1; yy < y + h - 1; yy += 2) g.fill(x + 4, yy, x + 5, yy + 1, PAPER[3]);
    }

    // ---- instruments ---------------------------------------------------------------------------

    /**
     * A gauge's needle from the hub at cx, cy: frac 0 is the scale's start, 1 its end (240 degrees
     * round); r the gauge's radius. Drawn pixel by pixel as the mockups draw it.
     */
    public static void needle(GuiGraphics g, int cx, int cy, int r, double frac, int colour) {
        double a = -2.1 + 4.2 * Math.max(0, Math.min(1, frac));
        int n = r * 2;
        for (int i = 0; i < n; i++) {
            double t = n == 1 ? 0 : i / (double) (n - 1);
            double rr = (r - 4.2) * t;
            px(g, (int) Math.round(cx + rr * Math.sin(a)), (int) Math.round(cy - rr * Math.cos(a)), colour);
        }
        px(g, (int) Math.round(cx - 2 * Math.sin(a)), (int) Math.round(cy + 2 * Math.cos(a)), INK);
        g.fill(cx - 1, cy - 1, cx + 2, cy + 2, IRON[4]);
        px(g, cx, cy, IRON[1]);
    }

    public static void px(GuiGraphics g, int x, int y, int colour) {
        g.fill(x, y, x + 1, y + 1, colour);
    }

    /**
     * The roller shutter that drops over the board while the page changes: wooden slats let down
     * to frac of the board's height, a brass foot with a handle.
     */
    public static void shutter(GuiGraphics g, int x0, int y0, int x1, int y1, double frac) {
        int h = (int) Math.round((y1 - y0) * frac);
        if (h <= 0) return;
        int slat = 6;
        for (int y = y0; y < y0 + h; y++) {
            int k = Math.floorMod(y - y0 + (slat - h % slat), slat);
            int c = k == 0 ? WOOD[1] : k < slat - 2 ? WOOD[2] : k == slat - 2 ? WOOD[3] : DARK;
            g.fill(x0, y, x1, y + 1, c);
        }
        g.fill(x0, y0 + h - 4, x1, y0 + h, BRASS[3]);
        g.fill(x0, y0 + h - 4, x1, y0 + h - 3, BRASS[1]);
        g.fill(x0, y0 + h - 1, x1, y0 + h, DARK);
        int mx = (x0 + x1) / 2;
        g.fill(mx - 8, y0 + h - 2, mx + 9, y0 + h + 2, DARK);
        g.fill(mx - 7, y0 + h - 1, mx + 8, y0 + h + 1, BRASS[2]);
    }
}
