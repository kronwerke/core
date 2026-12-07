package de.kronwerke.core.client.village;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.systems.RenderSystem;

import de.kronwerke.core.client.npc.NpcAssets;
import de.kronwerke.core.client.ui.Ui;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The journal's writing, ink on paper, laid out as tools/ui/bookview.py lays out the drafts:
 * on the left page the villager (the figure from its files on the server, its name, its
 * quests with ink boxes, what it can open for the player, and at the foot the player's points,
 * unlocks and lasting effects), on the right page the chosen quest (title and state, text,
 * tasks with their item or sign and a bar, rewards, and at the foot the button that puts it on
 * the screen's edge, or where to go). Nobody met yet: a title page and a word on how to start.
 *
 * A page is drawn for one spread (which villager, which quest, how far each column is
 * scrolled), so the turning page can draw the spread it comes from and the one it goes to.
 * Where the mouse can click and what its tooltip says is noted only for the spread that is
 * live; a page drawn into the turning page knows neither.
 */
final class JournalPages {
    static final int INK = 0xFF33231a, INK2 = 0xFF5a4230, INK_FADE = 0xFF8a6c50, INK_RED = 0xFF962f22, INK_GREEN = 0xFF3f6a2f, INK_BLUE = 0xFF2c5784;
    static final int CREAM = 0xFFf2ede3, BRASS_LIGHT = 0xFFfff3c4;
    private static final int ROW = 13;

    /** Which villager and quest a spread shows, and how far its list and its quest are scrolled. */
    record Spread(String villager, String quest, int listScroll, int pageScroll) {
        Spread with(int list, int page) {
            return new Spread(villager, quest, list, page);
        }
    }

    /** A place to click: a villager's tab, a quest in the list, the eye beside it, the follow button. */
    record Spot(int x0, int y0, int x1, int y1, String action, String villager, String quest) {
        boolean in(int mx, int my) {
            return mx >= x0 && mx < x1 && my >= y0 && my < y1;
        }
    }

    /** Clipping for scrolled columns, on the screen or in the picture of a turning page (which has its own pixels). */
    interface Clip {
        void on(GuiGraphics g, int x0, int y0, int x1, int y1);

        void off(GuiGraphics g);
    }

    static final Clip SCREEN = new Clip() {
        @Override
        public void on(GuiGraphics g, int x0, int y0, int x1, int y1) {
            g.enableScissor(x0, y0, x1, y1);
        }

        @Override
        public void off(GuiGraphics g) {
            g.disableScissor();
        }
    };

    /** A clip inside a picture whose pixel (0, 0) is the GUI's (ox, oy) and that is h pixels high. */
    static Clip picture(int ox, int oy, int h) {
        return new Clip() {
            @Override
            public void on(GuiGraphics g, int x0, int y0, int x1, int y1) {
                g.flush();
                RenderSystem.enableScissor(x0 - ox, oy + h - y1, Math.max(0, x1 - x0), Math.max(0, y1 - y0));
            }

            @Override
            public void off(GuiGraphics g) {
                g.flush();
                RenderSystem.disableScissor();
            }
        };
    }

    private final Font font;
    private final JournalBook book;
    private final ClientVillage.View view;
    private final Clip clip;
    /** The mouse, or far away for a page that is not live. */
    private final int mx, my;
    private final boolean live;
    final List<Spot> spots = new ArrayList<>();
    final List<Component> tip = new ArrayList<>();
    /** How far each column can be scrolled, found while drawing (0: it fits). */
    int listMax, pageMax;
    /** The columns, for the mouse wheel: x0, y0, x1, y1. */
    int[] listArea, pageArea;

    JournalPages(Font font, JournalBook book, ClientVillage.View view, Clip clip, int mx, int my, boolean live) {
        this.font = font;
        this.book = book;
        this.view = view;
        this.clip = clip;
        this.mx = live ? mx : -10000;
        this.my = live ? my : -10000;
        this.live = live;
    }

    static String tr(String key, String fallback, Object... args) {
        return de.kronwerke.core.Text.t(key, fallback, args).getString();
    }

    static ClientVillage.Villager villager(ClientVillage.View view, String kind) {
        for (ClientVillage.Villager v : view.villagers()) if (v.kind().equals(kind)) return v;
        return null;
    }

    static ClientVillage.Quest quest(ClientVillage.Villager v, String id) {
        if (v == null) return null;
        for (ClientVillage.Quest q : v.quests()) if (q.id().equals(id)) return q;
        return null;
    }

    private void spot(int x0, int y0, int x1, int y1, String action, String villager, String quest) {
        if (live) spots.add(new Spot(x0, y0, x1, y1, action, villager, quest));
    }

    private boolean over(int x0, int y0, int x1, int y1) {
        return mx >= x0 && mx < x1 && my >= y0 && my < y1;
    }

    // ---- small things in ink ----

    private void text(GuiGraphics g, String s, int x, int y, int colour) {
        g.drawString(font, s, x, y, colour, false);
    }

    private void bold(GuiGraphics g, String s, int x, int y, int width, int colour) {
        Component c = Component.literal(s).withStyle(ChatFormatting.BOLD);
        g.drawString(font, Ui.fit(font, c, width), x, y, colour, false);
    }

    /** Text broken into lines of at most w, ten pixels apart; returns where the next line would start. */
    private int wrap(GuiGraphics g, String s, int x, int y, int w, int colour) {
        for (FormattedCharSequence line : font.split(Component.literal(s), w)) {
            g.drawString(font, line, x, y, colour, false);
            y += 10;
        }
        return y;
    }

    private int lines(String s, int w) {
        return font.split(Component.literal(s), w).size();
    }

    private static void sign(GuiGraphics g, String name, int x, int y) {
        g.blitSprite(JournalBook.sprite("ink_" + name), x, y, 9, 9);
    }

    /** An ink line with a flourish in its middle. */
    static void flourish(GuiGraphics g, int x0, int y, int x1) {
        g.blitSprite(JournalBook.sprite("rule_line"), x0, y, x1 - x0, 5);
        g.blitSprite(JournalBook.sprite("rule_knot"), Math.floorDiv(x0 + x1, 2) - 8, y, 16, 5);
    }

    /** An item in its pencilled frame, or the sign of what is no item. */
    private void itemOrSign(GuiGraphics g, String item, String sign, int x, int y) {
        g.blitSprite(JournalBook.sprite("slot"), x, y, 18, 18);
        if (!item.isEmpty()) g.renderItem(Ui.icon(item), x + 1, y + 1);
        else sign(g, sign, x + 5, y + 5);
    }

    /** An ink frame with a wash in it, filled as far as frac. */
    private void bar(GuiGraphics g, int x0, int y, int x1, double frac, boolean done) {
        g.blitSprite(JournalBook.sprite("bar_frame"), x0, y, x1 - x0, 7);
        int inner = x1 - x0 - 2;
        int fill = (int) Math.round(inner * Math.max(0, Math.min(1, frac)));
        if (fill > 0) {
            g.blitSprite(JournalBook.sprite(done ? "bar_green" : "bar_brass"), x0 + 1, y + 1, fill, 5);
            if (fill < inner) g.fill(x0 + 1 + fill, y + 1, x0 + 2 + fill, y + 6, INK2);
        }
    }

    /** A pencilled scroll mark on the page's edge: dots for the track, ink for what is in view. */
    private static void scrollMark(GuiGraphics g, int x, int y0, int y1, int seen, int total, int at) {
        for (int y = y0; y < y1; y += 2) g.fill(x, y, x + 1, y + 1, JournalBook.PAPER[4]);
        int track = y1 - y0;
        int thumb = Math.max(8, track * seen / Math.max(1, total));
        int max = Math.max(1, total - seen);
        int top = y0 + (track - thumb) * Math.min(at, max) / max;
        g.fill(x - 1, top, x + 2, top + thumb, INK2);
    }

    // ---- the left page ----

    void left(GuiGraphics g, Spread s) {
        ClientVillage.Villager v = villager(view, s.villager());
        if (v == null) {
            title(g);
            return;
        }
        int[] r = book.left();
        if (book.compact) villagerSmall(g, v, s, r);
        else villagerFull(g, v, s, r);
    }

    private void villagerFull(GuiGraphics g, ClientVillage.Villager v, Spread s, int[] r) {
        int x0 = r[0], y0 = r[1], y1 = r[3];
        int x = x0 + 9, right = r[2] - 12;
        int pw = 54, ph = 98;
        portrait(g, v.kind(), x, y0 + 10, pw, ph);
        int tx = x + pw + 9;
        bold(g, v.name(), tx, y0 + 11, right - tx, INK_RED);
        long running = v.quests().stream().filter(q -> !q.done()).count();
        int yy = wrap(g, tr("village.journal.count", "%s laufend, %s abgeschlossen", running, v.quests().size() - running), tx, y0 + 23, right - tx, INK2);
        int ly = yy + 6;
        text(g, tr("village.journal.quests", "Aufträge"), tx, ly, INK_FADE);
        ly += 12;
        // what the villager opens sits under the picture; the list runs down to it, or to the foot
        int opensY = y0 + 10 + ph + 10;
        int footTop = footTop(x, y1, right);
        int listEnd = v.opens().isEmpty() ? footTop - 8 : Math.max(opensY - 2, ly + ROW);
        list(g, v, s, tx, ly, right, listEnd, r[2] - 6);
        if (!v.opens().isEmpty()) opens(g, v, x, opensY, right, footTop - 8);
        foot(g, x, y1, right);
    }

    private void villagerSmall(GuiGraphics g, ClientVillage.Villager v, Spread s, int[] r) {
        int x0 = r[0], y0 = r[1], y1 = r[3];
        int x = x0 + 9, right = r[2] - 10;
        g.blitSprite(JournalBook.sprite("face_frame"), x, y0 + 9, 24, 24);
        NpcAssets.Picture face = NpcAssets.picture(v.kind(), "face.png");
        if (face != null) g.blit(face.texture(), x + 2, y0 + 11, 0, 0, face.width(), face.height(), face.width(), face.height());
        int tx = x + 30;
        bold(g, v.name(), tx, y0 + 11, right - tx, INK_RED);
        long running = v.quests().stream().filter(q -> !q.done()).count();
        // in the smallest window the count takes two lines, and the list moves down for it
        int countEnd = wrap(g, tr("village.journal.count_short", "%s laufend, %s fertig", running, v.quests().size() - running), tx, y0 + 23, right - tx, INK2);
        int ly = y0 + 42 + Math.max(0, countEnd - (y0 + 33));
        text(g, tr("village.journal.quests", "Aufträge"), x, ly, INK_FADE);
        ly += 12;
        int footTop = footTop(x, y1, right);
        // the list as long as it is, up to the foot; what the villager opens below it where it fits whole
        int listEnd = Math.min(ly + rows(v) * ROW, footTop - 8);
        list(g, v, s, x, ly, right, listEnd, r[2] - 4);
        if (!v.opens().isEmpty() && listEnd + 6 + opensHeight(v, x, right) <= footTop - 8) opens(g, v, x, listEnd + 6, right, footTop - 8);
        foot(g, x, y1, right);
    }

    private int rows(ClientVillage.Villager v) {
        return v.quests().size() + (v.offer() || v.quests().isEmpty() ? 1 : 0);
    }

    /** The quests as a list with ink boxes, the chosen one marked, the followed one with an eye; it scrolls when it is longer than its room. */
    private void list(GuiGraphics g, ClientVillage.Villager v, Spread s, int tx, int top, int right, int bottom, int markX) {
        int total = rows(v) * ROW;
        int seen = bottom - top;
        listMax = Math.max(0, total - seen);
        int scroll = Math.max(0, Math.min(s.listScroll(), listMax));
        listArea = new int[] {tx - 4, top - 2, right + 4, bottom};
        boolean clipped = listMax > 0;
        if (clipped) clip.on(g, tx - 4, top - 2, right + 4, bottom);
        int ly = top - scroll;
        String followed = view.followed();
        for (ClientVillage.Quest q : v.quests()) {
            boolean sel = q.id().equals(s.quest());
            boolean inside = my >= top - 2 && my < bottom;
            boolean hover = inside && over(tx - 4, ly - 2, right + 4, ly + 11);
            if (sel) g.blitSprite(JournalBook.sprite("row_mark"), tx - 4, ly - 2, right + 3 - (tx - 4), 12);
            g.blitSprite(JournalBook.sprite(q.done() ? "box_done" : q.ready() ? "box_ready" : "box_open"), tx, ly, 10, 9);
            boolean follows = q.id().equals(followed);
            // the eye follows a running quest from here as the button does; it shows where the mouse is, or where it is followed
            boolean eye = !q.done() && (follows || hover);
            int tw = right - (tx + 13) - (eye ? 12 : 0);
            text(g, Ui.fit(font, q.title(), tw), tx + 13, ly + 1, q.done() ? INK_FADE : hover && !sel ? INK_RED : INK);
            if (eye) {
                boolean overEye = inside && over(right - 10, ly - 1, right + 1, ly + 10);
                g.blitSprite(JournalBook.sprite(follows || overEye ? "ink_eye_blue" : "ink_eye_fade"), right - 9, ly, 9, 9);
                if (overEye) tip.add(Component.literal(tr(follows ? "village.journal.unfollow" : "village.journal.follow", follows ? "Nicht mehr verfolgen" : "Verfolgen")));
            }
            int sy0 = Math.max(ly - 2, top - 2), sy1 = Math.min(ly + 11, bottom);
            if (sy1 > sy0) {
                if (!q.done()) spot(right - 10, sy0, right + 4, sy1, "follow", v.kind(), q.id());
                spot(tx - 4, sy0, right + 4, sy1, "quest", v.kind(), q.id());
            }
            ly += ROW;
        }
        if (v.offer()) {
            sign(g, "star_red", tx, ly);
            text(g, Ui.fit(font, tr("village.journal.offer_short", "Neue Aufgabe"), right - tx - 13), tx + 13, ly + 1, INK_RED);
        } else if (v.quests().isEmpty()) {
            text(g, tr("village.journal.none_yet", "Noch keine."), tx + 2, ly + 1, INK_FADE);
        }
        if (clipped) {
            clip.off(g);
            scrollMark(g, markX, top, bottom - 2, seen, total, scroll);
        }
    }

    private int opensHeight(ClientVillage.Villager v, int x, int right) {
        int h = 11;
        boolean lastOpen = false, first = true;
        for (ClientVillage.Opens o : v.opens()) {
            if (first || o.open() != lastOpen) h += 12;
            first = false;
            lastOpen = o.open();
            h += 11 + (o.text().isEmpty() ? 0 : lines(o.text(), right - x - 13) * 10) + 2;
        }
        return h;
    }

    /** What the villager opens for the player: what is still to come under one heading, what it opened under another. */
    private void opens(GuiGraphics g, ClientVillage.Villager v, int x, int oy, int right, int bottom) {
        flourish(g, x, oy, right);
        oy += 11;
        Boolean heading = null;
        // what is still to be opened first, then what is open
        for (boolean open : new boolean[] {false, true}) {
            for (ClientVillage.Opens o : v.opens()) {
                if (o.open() != open) continue;
                int need = 11 + (o.text().isEmpty() ? 0 : lines(o.text(), right - x - 13) * 10) + (heading == null || heading != open ? 12 : 0);
                if (oy + need > bottom) return;
                if (heading == null || heading != open) {
                    text(g, open ? tr("village.journal.opened", "Hat dir geöffnet") : tr("village.journal.opens", "Öffnet dir"), x, oy, INK_FADE);
                    oy += 12;
                    heading = open;
                }
                sign(g, open ? "tick_green" : "key", x, oy);
                text(g, Ui.fit(font, o.name(), right - x - 13), x + 13, oy, open ? INK2 : INK);
                oy += 11;
                if (!o.text().isEmpty()) oy = wrap(g, o.text(), x + 13, oy, right - x - 13, INK2);
                oy += 2;
            }
        }
    }

    private boolean footNarrow(int x, int right) {
        String s1 = unlockedLine(), s2 = lastingLine();
        return 12 + font.width(s1) + 12 + 12 + font.width(s2) > right - x;
    }

    private String unlockedLine() {
        return tr("village.journal.unlocked_n", "%s freigeschaltet", view.unlocks().size());
    }

    private String lastingLine() {
        return tr("village.journal.lasting_n", "%s dauerhaft", view.buffs().size());
    }

    /** Where the foot's flourish lies. */
    private int footTop(int x, int y1, int right) {
        int fy = y1 - (footNarrow(x, right) ? 37 : 27);
        if (view.points().isEmpty()) fy += 12;
        return fy - 6;
    }

    /** The foot of the left page: points, unlocks, lasting effects; on a narrow page one to a line. */
    private void foot(GuiGraphics g, int x, int y1, int right) {
        boolean narrow = footNarrow(x, right);
        int fy = footTop(x, y1, right) + 6;
        flourish(g, x, fy - 6, right);
        if (!view.points().isEmpty()) {
            ClientVillage.Points p = view.points().get(0);
            sign(g, "star", x, fy + 1);
            // where the line is cut, the name gives way and the number stays
            String value = ": " + Ui.number(p.value());
            text(g, Ui.fit(font, p.name(), right - x - 12 - font.width(value)) + value, x + 12, fy + 1, INK2);
            if (view.points().size() > 1 && over(x, fy, right, fy + 11)) {
                for (ClientVillage.Points q : view.points()) tip.add(Component.literal(q.name() + ": " + Ui.number(q.value())));
            }
            fy += 12;
        }
        String s1 = unlockedLine(), s2 = lastingLine();
        sign(g, "key", x, fy + 1);
        text(g, s1, x + 12, fy + 1, INK2);
        if (!view.unlocks().isEmpty() && over(x, fy, x + 12 + font.width(s1), fy + 11)) for (String u : view.unlocks()) tip.add(Component.literal(u));
        int sx = x + 12 + font.width(s1) + 12;
        if (narrow) {
            fy += 11;
            sx = x;
        }
        sign(g, "cup", sx, fy + 1);
        text(g, s2, sx + 12, fy + 1, INK2);
        if (!view.buffs().isEmpty() && over(sx, fy, sx + 12 + font.width(s2), fy + 11)) tip.addAll(view.buffs());
    }

    /** The villager as a sketch pasted into the book: its backdrop, the figure from its files, the paper corners over both. */
    private void portrait(GuiGraphics g, String kind, int x, int y, int w, int h) {
        g.blitSprite(JournalBook.sprite("portrait"), x, y, w, h);
        NpcAssets.Picture fig = NpcAssets.picture(kind, "figure.png");
        if (fig != null) {
            // it stands on its shadow; what is taller than the picture is cut at the top
            int fx = x + 2 + (w - 4 - fig.width()) / 2, fy = y + 2 + h - 11 - fig.height();
            int top = Math.max(fy, y + 2), left = Math.max(fx, x + 2), rightX = Math.min(fx + fig.width(), x + w - 2);
            if (rightX > left) g.blit(fig.texture(), left, top, left - fx, top - fy, rightX - left, fy + fig.height() - top, fig.width(), fig.height());
        }
        g.blitSprite(JournalBook.sprite("portrait_corners"), x - 1, y - 1, w + 3, h + 3);
    }

    /** Nobody met yet: the journal's title page. */
    private void title(GuiGraphics g) {
        int[] r = book.left();
        int x0 = r[0], y0 = r[1], x1 = r[2], y1 = r[3];
        int cx = Math.floorDiv(x0 + x1, 2);
        String title = tr("village.journal", "Tagebuch");
        Component t = Component.literal(title).withStyle(ChatFormatting.BOLD);
        g.drawString(font, t, cx - font.width(t) / 2, y0 + 24, INK_RED, false);
        String sub = view.season().isEmpty() ? "Kronwerke" : seasonLine(view.season());
        text(g, sub, cx - font.width(sub) / 2, y0 + 36, INK2);
        flourish(g, cx - 44, y0 + 49, cx + 44);
        int ey = book.compact ? Math.min(y0 + 112, y1 - 50) : y0 + 112;
        g.blitSprite(JournalBook.sprite("emblem"), cx - 35, ey - 35, 71, 71);
        var player = net.minecraft.client.Minecraft.getInstance().player;
        if (player != null) {
            String owner = tr("village.journal.owner", "Gehört: %s", player.getGameProfile().getName());
            text(g, owner, cx - font.width(owner) / 2, y1 - 34, INK2);
        }
    }

    /** "Kronwerke Season 2" as the server names its season, set as the title page has it: "Kronwerke, Season 2". */
    private static String seasonLine(String season) {
        return season.startsWith("Kronwerke ") ? "Kronwerke, " + season.substring(10) : season;
    }

    // ---- the right page ----

    void right(GuiGraphics g, Spread s) {
        ClientVillage.Villager v = villager(view, s.villager());
        if (v == null) {
            start(g);
            return;
        }
        ClientVillage.Quest q = quest(v, s.quest());
        if (q == null) {
            nothing(g, v);
            return;
        }
        int[] r = book.right();
        int x0 = r[0], y0 = r[1], x1 = r[2], y1 = r[3];
        boolean back = q.ready() && !q.auto();
        int footH = q.done() ? (q.offered() || q.again() > 0 ? 34 : 4) : back ? 34 : 28;
        int bottom = y1 - footH;
        pageArea = new int[] {x0, y0, x1, bottom};
        // the page is drawn once to know how long it is, then where it is scrolled to
        int total = body(g, v, q, s, x0, y0, x1, -1);
        int seen = bottom - y0;
        pageMax = Math.max(0, total - seen);
        int scroll = Math.max(0, Math.min(s.pageScroll(), pageMax));
        boolean clipped = pageMax > 0;
        if (clipped) clip.on(g, x0, y0 + 1, x1, bottom);
        body(g, v, q, s, x0, y0 - scroll, x1, bottom);
        if (clipped) {
            clip.off(g);
            scrollMark(g, x1 - 4, y0 + 4, bottom - 2, seen, total + 6, scroll);
        }
        questFoot(g, v, q, x0, y1, x1);
    }

    /** The quest's writing from its title down; with bottom -1 it only measures. Returns its height. */
    private int body(GuiGraphics g, ClientVillage.Villager v, ClientVillage.Quest q, Spread s, int x0, int y0, int x1, int bottom) {
        boolean draw = bottom >= 0;
        int x = x0 + 12, right = x1 - 9;
        int y = y0 + 11;
        String label = q.done() ? tr("village.journal.done", "fertig") : q.ready() ? tr("village.journal.ready", "bereit") : tr("village.journal.running", "läuft");
        int sw = font.width(label) + 10;
        if (draw) {
            if (!q.done() && !q.ready()) text(g, label, right - font.width(label), y, INK_BLUE);
            else if (q.ready()) {
                g.blitSprite(JournalBook.sprite("stamp"), right - sw, y - 3, sw, 14);
                text(g, label, right - sw + 5, y, INK_RED);
            }
            bold(g, q.title(), x, y, right - x - sw - 6, INK_RED);
        }
        y += 12;
        if (draw) flourish(g, x, y, q.done() ? right - 22 : right);
        y += 10;
        if (draw && q.done()) g.blitSprite(JournalBook.sprite("seal"), right - 19, y0 + 4, 19, 19);
        if (q.repeats()) {
            // a quest that comes back: how often, and how often it was done; beside the seal of a finished one
            int w = right - x - (q.done() ? 22 : 0);
            String often = repeatLine(q);
            y = (draw ? wrap(g, often, x, y, w, INK_BLUE) : y + 10 * lines(often, w)) + 3;
        }
        if (!q.text().isEmpty()) y = draw ? wrap(g, q.text(), x, y, right - x, q.done() ? INK2 : INK) : y + 10 * lines(q.text(), right - x);
        y += 7;
        if (!q.tasks().isEmpty()) {
            if (draw) text(g, tr("village.journal.tasks", "Aufgaben"), x, y, INK_FADE);
            y += 12;
            for (ClientVillage.Task t : q.tasks()) {
                int h = taskHeight(t, x, right);
                if (draw && y < bottom && y + h - 2 > y0) task(g, t, x, y, right);
                y += h;
            }
            y += 3;
        }
        if (!q.rewards().isEmpty()) {
            if (draw) text(g, q.done() ? tr("village.journal.rewarded", "Erhalten") : tr("village.journal.rewards", "Belohnung"), x, y, INK_FADE);
            y += 12;
            for (ClientVillage.Reward rw : q.rewards()) {
                if (draw && y < bottom && y + 18 > y0) {
                    String sign = switch (rw.kind()) {
                        case "unlock" -> "key";
                        case "points" -> "star";
                        case "counter" -> "quill";
                        default -> "cup";
                    };
                    itemOrSign(g, rw.kind().equals("item") ? rw.icon() : "", sign, x, y);
                    g.drawString(font, Ui.fit(font, rw.label(), right - x - 24), x + 24, y + 5, rw.kind().equals("unlock") ? INK_RED : INK, false);
                }
                y += 20;
            }
        }
        return y - y0;
    }

    private String count(ClientVillage.Task t) {
        return t.need() > 1 ? Ui.number(t.have()) + " / " + Ui.number(t.need())
                : t.done() ? tr("village.journal.task_done", "erledigt") : tr("village.journal.task_open", "offen");
    }

    /** A task's line beside its count, broken where it does not fit: what a task wants is never cut (a place's coordinates are in it). */
    private List<FormattedCharSequence> taskLines(ClientVillage.Task t, int x, int right) {
        return font.split(t.label(), Math.max(40, right - (x + 24) - font.width(count(t)) - 6));
    }

    private int taskHeight(ClientVillage.Task t, int x, int right) {
        return 14 + 10 * Math.max(1, taskLines(t, x, right).size());
    }

    /** A task: its item (or sign) in a pencilled frame, its line and count, the bar under it. */
    private void task(GuiGraphics g, ClientVillage.Task t, int x, int y, int right) {
        boolean done = t.done();
        String sign = switch (t.type()) {
            case "kill" -> "sword";
            case "explore" -> "compass";
            case "talk" -> "talk";
            case "visit" -> "flag";
            case "counter" -> "quill";
            default -> "hand";
        };
        itemOrSign(g, t.icon(), sign, x, y);
        if (done) g.blitSprite(JournalBook.sprite("box_done"), x + 11, y - 2, 10, 9);
        String count = count(t);
        int cw = font.width(count);
        int lx = x + 24;
        int ly = y;
        for (FormattedCharSequence line : taskLines(t, x, right)) {
            g.drawString(font, line, lx, ly, done ? INK2 : INK, false);
            ly += 10;
        }
        text(g, count, right - cw, y, done ? INK_GREEN : t.need() > 1 ? INK : INK_FADE);
        bar(g, lx, Math.max(ly, y + 10), right, t.need() <= 0 ? 1 : t.have() / (double) t.need(), done);
    }

    // ---- a quest that comes back ----

    /** "Täglich, 3 mal erledigt": how a quest repeats and how often it was done. */
    private static String repeatLine(ClientVillage.Quest q) {
        String often = switch (q.repeat()) {
            case "daily" -> tr("village.journal.repeat.daily", "Jeden Tag neu");
            case "weekly" -> tr("village.journal.repeat.weekly", "Jede Woche neu");
            default -> tr("village.journal.repeat.again", "Kommt wieder");
        };
        if (q.runs() <= 0) return often;
        return often + ", " + (q.runs() == 1 ? tr("village.journal.runs_once", "einmal erledigt") : tr("village.journal.runs", "%s mal erledigt", q.runs()));
    }

    /** A moment as the player's own clock has it: "heute, 04:00 Uhr", "morgen, ...", a weekday within the week, a date after it. */
    static String when(long seconds) {
        java.time.ZonedDateTime at = java.time.Instant.ofEpochSecond(seconds).atZone(java.time.ZoneId.systemDefault());
        String time = at.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"));
        long days = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), at.toLocalDate());
        if (days <= 0) return tr("village.journal.when.today", "heute, %s Uhr", time);
        if (days == 1) return tr("village.journal.when.tomorrow", "morgen, %s Uhr", time);
        java.util.Locale locale = java.util.Locale.forLanguageTag(net.minecraft.client.Minecraft.getInstance().getLanguageManager().getSelected().replace('_', '-'));
        String day = days < 7 ? at.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, locale) : at.format(java.time.format.DateTimeFormatter.ofPattern("d.M."));
        return tr("village.journal.when.day", "%s, %s Uhr", day, time);
    }

    /** The foot of the quest's page: the button that follows it, or where to go now. */
    private void questFoot(GuiGraphics g, ClientVillage.Villager v, ClientVillage.Quest q, int x0, int y1, int x1) {
        int x = x0 + 12, right = x1 - 9;
        int fy = y1 - 26;
        if (q.done()) {
            // a quest that repeats: where to take it again, or from when; nothing while no day for it is in sight
            if (q.offered()) {
                flourish(g, x, fy - 4, right);
                sign(g, "arrow_red", x, fy + 7);
                wrap(g, tr("village.journal.again_now", "Wieder zu haben bei: %s.", v.name()), x + 13, fy + 4, right - x - 13, INK_RED);
            } else if (q.again() > 0) {
                flourish(g, x, fy - 4, right);
                wrap(g, tr("village.journal.again", "Wieder zu haben: %s.", when(q.again())), x, fy + 4, right - x, INK2);
            }
            return;
        }
        if (q.ready()) {
            if (q.auto()) return;
            flourish(g, x, fy - 4, right);
            sign(g, "arrow_red", x, fy + 7);
            wrap(g, tr("village.journal.back", "Zurück zu: %s. Dort abgeben und abschließen.", v.name()), x + 13, fy + 4, right - x - 13, INK_RED);
            return;
        }
        boolean follows = q.id().equals(view.followed());
        String label = follows ? tr("village.journal.unfollow", "Nicht mehr verfolgen") : tr("village.journal.follow", "Verfolgen");
        // on the narrowest page the long label gives way to a short one
        if (follows && font.width(label) + 6 > right - x) label = tr("village.journal.unfollow_short", "Nicht verfolgen");
        int bw = Math.min(right - x, font.width(label) + 20);
        int bx = right - bw, by = fy + 4;
        boolean hover = over(bx, by, bx + bw, by + 18);
        g.blitSprite(JournalBook.sprite((follows ? "plate" : "plate_main") + (hover ? "_hover" : "")), bx, by, bw, 18);
        String shown = Ui.fit(font, label, bw - 6);
        int tw = font.width(shown);
        g.drawString(font, shown, bx + (bw - tw) / 2 + (bw % 2), by + 5, hover ? BRASS_LIGHT : CREAM, true);
        spot(bx, by, bx + bw, by + 18, "follow", v.kind(), q.id());
        String word = tr("village.journal.followed", "verfolgt");
        if (follows && x + 12 + font.width(word) + 6 < bx) {
            sign(g, "eye_blue", x, fy + 9);
            text(g, word, x + 12, fy + 9, INK_BLUE);
        }
    }

    /** A villager without a quest chosen (it has none): what it has for the player. */
    private void nothing(GuiGraphics g, ClientVillage.Villager v) {
        int[] r = book.right();
        int x = r[0] + 12, right = r[2] - 9, y = r[1] + 26;
        String s = v.offer() ? tr("village.journal.offer", "Hat eine Aufgabe für dich.") : tr("village.journal.nothing", "Hat gerade nichts für dich.");
        y = wrap(g, s, x, y, right - x, v.offer() ? INK_RED : INK2) + 4;
        if (v.offer()) wrap(g, tr("village.journal.none_hint", "Sprich die Leute an: ein Rechtsklick genügt."), x, y, right - x, INK2);
    }

    /** Nobody met yet: how to start, and a pencilled frame for every face still to be met. */
    private void start(GuiGraphics g) {
        int[] r = book.right();
        int x = r[0] + 12, right = r[2] - 9, y1 = r[3];
        int y = r[1] + 26;
        y = wrap(g, tr("village.journal.none", "Du kennst noch niemanden im Dorf."), x, y, right - x, INK) + 4;
        y = wrap(g, tr("village.journal.none_hint", "Sprich die Leute an: ein Rechtsklick genügt."), x, y, right - x, INK2) + 12;
        flourish(g, x, y, right);
        y += 14;
        y = wrap(g, tr("village.journal.meet", "Wen du kennenlernst, bekommt hier eine Seite und einen Reiter mit seinem Gesicht am Rand des Buchs."), x, y, right - x, INK2);
        y += 10;
        String key = tr("village.journal.key", "Das Tagebuch öffnest du mit [%s].", ClientVillage.JOURNAL.getTranslatedKeyMessage().getString());
        int keyY = y1 - 22;
        int faces = Math.min(10, de.kronwerke.core.client.npc.NpcFiles.villagers());
        int perRow = Math.max(1, Math.min(5, (right - x + 4) / 26));
        int fx0 = x + (right - x - (perRow * 26 - 4)) / 2;
        for (int i = 0; i < faces; i++) {
            int row = i / perRow, col = i % perRow;
            int fx = fx0 + col * 26 + (row % 2 == 1 ? 13 : 0), fy = y + row * 26;
            if (fy + 22 > keyY - 4 || fx + 22 > right + 4) break;
            g.blitSprite(JournalBook.sprite("frame_dotted"), fx, fy, 22, 22);
            text(g, "?", fx + 9, fy + 7, JournalBook.PAPER[4]);
        }
        wrap(g, key, x, keyY, right - x, INK_FADE);
    }
}
