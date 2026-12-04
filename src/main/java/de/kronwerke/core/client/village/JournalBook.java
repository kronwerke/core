package de.kronwerke.core.client.village;

import java.util.List;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.client.npc.NpcAssets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * The open book the journal is drawn in, as tools/ui/bookview.py (draw_book) lays it out: the
 * leather cover with its brass corners, the snow on its top edge, two pages with the stack of
 * pages at their outer edges and the fold between them, the headbands, the ribbon, the close
 * stud on the cover's corner, and a register tab with the villager's face for everybody the
 * player knows. Every piece is a sprite of textures/gui/sprites/journal (tools/ui/sprites.py),
 * one texel to a GUI pixel, laid at whole GUI pixels; stretched pieces are nine-slices and
 * tiles, so nothing is ever scaled.
 *
 * At full size the book is 452 by 262. A window too small for it gets the small book of the
 * drafts (tagebuch-kleinstes-fenster): as large as the window allows, without the ribbon, with
 * the villager's face instead of the figure on the left page.
 */
final class JournalBook {
    static final int FULL_W = 452, FULL_H = 262;
    static final int TAB_W = 36, TAB_H = 24, TAB_STEP = 28;
    /** The snow sprite is as wide as the snow on the full book; a smaller book shows its start. */
    private static final int SNOW_W = FULL_W - 30, SNOW_H = 4;

    static final int L4 = 0xFF301712;
    static final int[] PAPER = {0xFFf6ecd3, 0xFFefe2c3, 0xFFe6d4ae, 0xFFd6bf92, 0xFFbfa373, 0xFF987a4e, 0xFF6e5434};

    final int x, y, w, h;
    final boolean compact;
    /** The page block, and the fold. */
    final int px0, py0, px1, py1, spine;
    final int ribbon;
    final int tabsTop;

    private JournalBook(int x, int y, int w, int h, boolean compact, int ribbon) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        this.compact = compact;
        this.ribbon = ribbon;
        px0 = x + 10;
        py0 = y + 8;
        px1 = x + w - 10;
        py1 = y + h - 9;
        spine = Math.floorDiv(px0 + px1, 2);
        tabsTop = y + (compact ? 12 : 16);
    }

    /** The book for a screen of this size (in GUI pixels). */
    static JournalBook of(int gw, int gh) {
        // the full book wants its tabs (24 px beyond the cover) and the snow above it inside the window
        if (gw >= FULL_W + 28 && gh >= FULL_H + 6) {
            int x = Math.min((gw - FULL_W - 14) / 2, gw - FULL_W - 26);
            int y = (gh - FULL_H) / 2;
            // the ribbon hangs out under the cover as far as the window lets it
            int room = gh - (y + FULL_H - 9 - 6);
            int ribbon = Math.min(30, room - 1);
            return new JournalBook(x, y, FULL_W, FULL_H, false, ribbon >= 10 ? ribbon : 0);
        }
        int w = Math.min(FULL_W, gw - 34), h = Math.min(FULL_H, gh - 12);
        return new JournalBook((gw - w - 22) / 2, (gh - h) / 2, w, h, true, 0);
    }

    /** The left page's writing area: x0, y0, x1, y1. */
    int[] left() {
        return new int[] {px0 + 5, py0, spine - 1, py1 - 4};
    }

    int[] right() {
        return new int[] {spine + 1, py0, px1 - 5, py1 - 4};
    }

    /** Where the tabs stand: one step per villager, as many as fit. */
    int tabStep(int n) {
        return Math.min(TAB_STEP, (py1 - py0 - 24) / Math.max(1, n));
    }

    static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(KronwerkeCore.MOD_ID, "journal/" + name);
    }

    /** A villager's tab: its own leather, or the cover's for a villager this game has no colour for. */
    static ResourceLocation tab(String kind, boolean open) {
        String k = KINDS.contains(kind) ? kind : "default";
        return sprite("tab_" + k + (open ? "_open" : ""));
    }

    private static final List<String> KINDS = List.of("sorceress", "mechanic", "scientist", "smith", "clockmaker", "huntress", "innkeeper", "gardener", "cartographer");

    /** Cover, snow, the tabs not chosen, the pages without writing, the chosen tab. */
    void drawBase(GuiGraphics g, List<String> kinds, String chosen, int hoverTab) {
        boolean tabs = !kinds.isEmpty();
        g.blitSprite(sprite("shadow"), x + 3, y + 4, w + (tabs ? 12 : 0), h);
        g.blitSprite(sprite("cover"), x, y, w, h);
        g.blitSprite(sprite("snow"), SNOW_W, SNOW_H, 0, 0, x + 15, y - 3, Math.min(SNOW_W, w - 30), SNOW_H);
        int step = tabStep(kinds.size());
        int chosenY = Integer.MIN_VALUE;
        for (int i = 0; i < kinds.size(); i++) {
            String k = kinds.get(i);
            int ty = tabsTop + i * step;
            if (k.equals(chosen)) {
                chosenY = ty;
                continue;
            }
            // a tab under the mouse comes out a pixel, so it is seen that it can be clicked
            int out = i == hoverTab ? 1 : 0;
            g.blitSprite(tab(k, false), px1 - 6 + out, ty, TAB_W, TAB_H);
            face(g, k, px1 - 6 + out + TAB_W - 23, ty + 3);
        }
        pages(g);
        if (chosenY != Integer.MIN_VALUE) {
            g.blitSprite(tab(chosen, true), px1 - 6, chosenY, TAB_W + 4, TAB_H);
            face(g, chosen, px1 - 6 + TAB_W + 4 - 23, chosenY + 3);
        }
    }

    /** The pages without writing: paper, the stack at the outer edges and below, the fold. */
    void pages(GuiGraphics g) {
        // the pages throw a little shadow onto the leather to their right and below
        g.fill(px0 + 1, py1, px1 + 1, py1 + 1, L4);
        g.fill(px1, py0 + 1, px1 + 1, py1, L4);
        g.blitSprite(sprite("paper"), px0, py0, px1 - px0, py1 - py0);
        g.blitSprite(sprite("page_edge"), px0, py0 + 1, 5, py1 - py0 - 1);
        g.blitSprite(sprite("page_edge_right"), px1 - 5, py0 + 1, 5, py1 - py0 - 1);
        g.blitSprite(sprite("page_bottom"), px0 + 5, py1 - 4, px1 - px0 - 10, 4);
        g.fill(px0, py1 - 1, px0 + 1, py1, L4);
        g.fill(px0 + 1, py1 - 1, px0 + 2, py1, PAPER[5]);
        g.fill(px1 - 1, py1 - 1, px1, py1, L4);
        g.fill(px1 - 2, py1 - 1, px1 - 1, py1, PAPER[5]);
        g.fill(px0, py0, px1, py0 + 1, PAPER[3]);
        g.blitSprite(sprite("gutter_left"), spine - 14, py0 + 1, 14, py1 - 4 - py0 - 1);
        g.blitSprite(sprite("gutter_right"), spine, py0 + 1, 14, py1 - 4 - py0 - 1);
        g.blitSprite(sprite("fold_foot"), spine - 6, py1 - 4, 12, 2);
        g.blitSprite(sprite("fold_head"), spine - 7, py0, 14, 3);
        g.fill(spine - 1, py0 + 2, spine, py1 - 2, PAPER[6]);
        g.fill(spine, py0 + 2, spine + 1, py1 - 2, PAPER[5]);
        g.blitSprite(sprite("headband"), spine - 5, py0 - 3, 10, 4);
        g.blitSprite(sprite("headband"), spine - 5, py1 - 1, 10, 4);
    }

    /** What lies over the pages' writing: the ribbon out of the fold, the close stud. */
    void drawTop(GuiGraphics g, boolean closeHover) {
        if (ribbon > 0) g.blitSprite(sprite("ribbon"), spine + 3, py1 - 6, 7, ribbon);
        g.blitSprite(sprite(closeHover ? "close_hover" : "close"), x + w - 12, y - 1, 13, 13);
    }

    boolean overClose(int mx, int my) {
        int cx = x + w - 12, cy = y - 1;
        return mx >= cx && mx < cx + 13 && my >= cy && my < cy + 13;
    }

    /** Which tab is under the mouse, or -1; the chosen one is a little wider. */
    int tabAt(List<String> kinds, String chosen, int mx, int my) {
        int step = tabStep(kinds.size());
        // the later tabs lie over the earlier ones where they overlap, and the chosen one over all
        for (int i = 0; i < kinds.size(); i++) {
            int ty = tabsTop + i * step;
            if (kinds.get(i).equals(chosen) && mx >= px1 && mx < px1 - 6 + TAB_W + 4 && my >= ty && my < ty + TAB_H) return i;
        }
        for (int i = kinds.size() - 1; i >= 0; i--) {
            int ty = tabsTop + i * step;
            if (mx >= px1 && mx < px1 - 6 + TAB_W && my >= ty && my < ty + TAB_H) return i;
        }
        return -1;
    }

    /** A villager's face from its files on the server (face.png, 20 by 20); the tabs show its 18 by 18 from x 1. */
    static void face(GuiGraphics g, String kind, int x, int y) {
        NpcAssets.Picture p = NpcAssets.picture(kind, "face.png");
        if (p == null) return;
        g.blit(p.texture(), x, y, 1, 0, 18, 18, p.width(), p.height());
    }
}
