package de.kronwerke.core.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.blaze3d.systems.RenderSystem;

import de.kronwerke.core.client.ui.Brand;
import de.kronwerke.core.client.ui.Ui;
import de.kronwerke.core.net.TabPayloads;
import de.kronwerke.core.tab.Tags;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.DisplaySlot;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/**
 * The tab list, drawn by Core in the look of its windows: the logo and the partner's on top,
 * the players by rank with their head, badge and name and the world they are in, and below
 * who is where and the running goal. The server's ticks per second and the studio's logo
 * sit in the head's corners.
 *
 * It takes the place of the game's own list on a server that sends what it needs
 * (net/TabPayloads). Elsewhere, and while a scoreboard uses the list, the game draws its own.
 * While it is open the boss bars step aside: the goal stands in the list's foot.
 */
public final class TabOverlay {
    private static final ResourceLocation TAVURU = ResourceLocation.fromNamespaceAndPath("kronwerke", "textures/gui/brand/tavuru.png");
    private static final ResourceLocation TAVURU_SMALL = ResourceLocation.fromNamespaceAndPath("kronwerke", "textures/gui/brand/tavuru_small.png");
    private static final int TV_W = 341, TV_H = 48, TVS_W = 170, TVS_H = 24;
    private static final ResourceLocation ELCHI = ResourceLocation.fromNamespaceAndPath("kronwerke", "textures/gui/brand/elchi.png");
    private static final ResourceLocation ELCHI_SMALL = ResourceLocation.fromNamespaceAndPath("kronwerke", "textures/gui/brand/elchi_small.png");
    private static final int EL_W = 63, EL_H = 48, ELS_W = 32, ELS_H = 24;
    private static final String STUDIO = "Elchi Studios";
    /** The worlds in the order the foot counts them, with their German names for clients without a translation. */
    private static final String[] WORLDS = {"overworld", "mining", "nether", "end", "aether", "other"};
    private static final String[] WORLD_NAMES = {"Hauptwelt", "Minenwelt", "Nether", "End", "Aether", "Andere Welt"};

    private static final int ROW = 9, HEAD = 8, ICON = 8, PAD = 8, GAP = 9, MAX_ROWS = 20, MAX_PLAYERS = 120;
    /** In the foot's line: the space before a world, and the gap its picture is drawn in (three spaces are twelve pixels, the picture is eight). */
    private static final String BEFORE = "   ", SLOT = "   ";
    /** A name is never cut shorter than this to make the list fit; the whole list shrinks instead. */
    private static final int MIN_NAME = 70;

    private static final Map<UUID, TabPayloads.Entry> ENTRIES = new HashMap<>();
    private static TabPayloads.Info info;

    private TabOverlay() {
    }

    public static void players(TabPayloads.Players p) {
        ENTRIES.clear();
        for (TabPayloads.Entry e : p.list()) ENTRIES.put(e.id(), e);
    }

    public static void info(TabPayloads.Info i) {
        info = i;
    }

    public static void forget() {
        ENTRIES.clear();
        info = null;
    }

    /** The stage of a goal for its colour, or -1 when the server did not say. */
    public static int stageOf(String goal) {
        return info != null && info.goal().equals(goal) ? info.stage() : -1;
    }

    /** Whether Core's list is on the screen right now. */
    public static boolean showing() {
        Minecraft mc = Minecraft.getInstance();
        return info != null && mc.player != null && mc.level != null && mc.options.keyPlayerList.isDown()
                && mc.level.getScoreboard().getDisplayObjective(DisplaySlot.LIST) == null;
    }

    public static void onLayer(RenderGuiLayerEvent.Pre e) {
        boolean list = e.getName().equals(VanillaGuiLayers.TAB_LIST);
        if (!list && !e.getName().equals(VanillaGuiLayers.BOSS_OVERLAY)) return;
        if (!showing() || !de.kronwerke.core.net.Switches.on(de.kronwerke.core.net.Switches.TAB)) return;
        e.setCanceled(true);
        if (list) render(e.getGuiGraphics());
    }

    private record Row(PlayerInfo player, String name, int nameW, Component badge, int colour, int order, String where, boolean self) {
    }

    private record Layout(int cols, int perCol, boolean compact, int[] nameW, int colW, int w, int h, int headH, int footH) {
    }

    private static Row row(Minecraft mc, Font font, PlayerInfo p) {
        TabPayloads.Entry e = ENTRIES.get(p.getProfile().getId());
        String rank = e == null ? "member" : "streamer".equals(e.rank()) ? "twitch" : e.rank();
        Tags.Tag tag = Tags.get(rank);
        if (tag == null) tag = Tags.get("member");
        String name = p.getProfile().getName();
        Integer rgb = tag.colour().getColor();
        int colour = p.getGameMode() == GameType.SPECTATOR ? Ui.MUTED : "member".equals(tag.id()) || rgb == null ? Ui.TEXT : 0xFF000000 | readable(rgb);
        return new Row(p, name, font.width(name), tag.badge(), colour, e == null ? 999 : e.order(), e == null ? "" : e.where(),
                p.getProfile().getId().equals(mc.player.getUUID()));
    }

    private static Layout layout(List<Row> rows, int cols, boolean compact, int badgeW, int headW, int footW, int maxW, boolean goal) {
        int n = rows.size();
        int perCol = Math.max(1, (n + cols - 1) / cols);
        int[] nameW = new int[cols];
        for (int i = 0; i < n; i++) nameW[i / perCol] = Math.max(nameW[i / perCol], rows.get(i).nameW());
        int fixed = HEAD + 2 + badgeW + 4 + ICON;
        int room = (maxW - 2 * PAD - (cols - 1) * GAP) / cols - fixed;      // what a name may take when it gets tight
        int list = 0;
        for (int c = 0; c < cols; c++) {
            if (room >= MIN_NAME) nameW[c] = Math.min(nameW[c], room);
            list += fixed + nameW[c];
        }
        list += (cols - 1) * GAP;
        int w = Math.max(list, Math.max(headW, footW)) + 2 * PAD;
        int headH = compact ? 13 : 18;
        int footH = 9 + (goal ? compact ? 18 : 21 : 0);
        int h = 2 * PAD + headH + 5 + perCol * ROW + 7 + footH;
        return new Layout(cols, perCol, compact, nameW, fixed, w, h, headH, footH);
    }

    private static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        List<Row> rows = new ArrayList<>();
        for (PlayerInfo p : mc.player.connection.getListedOnlinePlayers()) rows.add(row(mc, font, p));
        rows.sort(Comparator.comparingInt(Row::order).thenComparing(Row::name, String::compareToIgnoreCase));
        if (rows.size() > MAX_PLAYERS) rows = rows.subList(0, MAX_PLAYERS);
        int badgeW = 0;
        for (Row r : rows) badgeW = Math.max(badgeW, font.width(r.badge()));

        int sw = g.guiWidth(), sh = g.guiHeight();
        boolean goal = !info.goal().isEmpty();
        // the head holds the two logos in the middle and a small block in each corner
        int headW = Brand.width(14) + 17 + Math.round(9 * TV_W / (float) TV_H) + 2 * (Mth.ceil(font.width(STUDIO) * small(mc.getWindow().getGuiScale())) + 8);
        Component[] foot = footLines(rows);
        int footW = font.width(foot[0]);

        // the roomiest picture that fits: first above the hearts, then down to the hotbar; few columns first
        Layout l = null;
        find:
        for (int avail : new int[]{sh - 44, sh - 26}) {
            for (int cols = 1; cols <= 6; cols++) {
                if ((rows.size() + cols - 1) / cols > MAX_ROWS) continue;
                for (int tight = 0; tight < 2; tight++) {
                    Layout t = layout(rows, cols, tight == 1, badgeW, headW, tight == 1 ? font.width(foot[1]) : footW, sw - 8, goal);
                    if (t.h() <= avail && t.w() <= sw - 8) {
                        l = t;
                        break find;
                    }
                }
            }
        }
        float scale = 1f;
        if (l == null) {
            // more players than any picture holds at this size: the tightest one, made smaller as a whole
            int cols = Math.max(1, (rows.size() + MAX_ROWS - 1) / MAX_ROWS);
            l = layout(rows, cols, true, badgeW, headW, font.width(foot[1]), Integer.MAX_VALUE / 2, goal);
            scale = Math.min((sw - 8) / (float) l.w(), (sh - 28) / (float) l.h());
        }

        g.pose().pushPose();
        g.pose().translate(Math.round((sw - l.w() * scale) / 2f), 2f, 0f);
        g.pose().scale(scale, scale, 1f);
        draw(g, mc, font, rows, l, foot, scale);
        g.pose().popPose();
    }

    private static void draw(GuiGraphics g, Minecraft mc, Font font, List<Row> rows, Layout l, Component[] foot, float scale) {
        int w = l.w(), h = l.h();
        Ui.panel(g, 0, 0, w, h);
        double px = mc.getWindow().getGuiScale() * scale;

        // the head: the logo, a small x and the partner's lettering in the middle; the server's
        // ticks per second in the left corner, the studio in the right one
        int logoH = l.compact() ? 12 : 14, tvH = l.compact() ? 8 : 9;
        int logoW = Brand.width(logoH), tvW = Math.round(tvH * TV_W / (float) TV_H);
        int x = (w - (logoW + 17 + tvW)) / 2, y = PAD;
        Brand.draw(g, x, y + (l.headH() - logoH) / 2, logoH, px, 1f);
        g.drawString(font, "x", x + logoW + 6, y + (l.headH() - 8) / 2, Ui.MUTED, false);
        partner(g, x + logoW + 17, y + (l.headH() - tvH) / 2 + 1, tvW, tvH, px);
        float tiny = small(px);
        int big = l.compact() ? 8 : 12, small = Mth.ceil(8 * tiny);
        int top = y + Math.max(0, (l.headH() - big - 1 - small) / 2);
        String tps = String.format(java.util.Locale.ROOT, "%.1f", info.tps());
        // each corner block is as wide as its widest line and sits against the panel's edge
        int tpsW = Math.max(font.width(tps), Mth.ceil(font.width("TPS") * tiny)), studioW = Mth.ceil(font.width(STUDIO) * tiny);
        g.drawString(font, tps, PAD + (tpsW - font.width(tps)) / 2, top + (big - 8), 0xFF000000 | grade(info.tps() >= 19.5f, info.tps() >= 17f), false);
        tiny(g, font, "TPS", PAD + tpsW / 2f, top + big + 1, tiny, Ui.MUTED);
        int elW = Math.round(big * EL_W / (float) EL_H);
        studio(g, w - PAD - studioW / 2 - elW / 2, top, elW, big, px);
        tiny(g, font, STUDIO, w - PAD - studioW / 2f, top + big + 1, tiny, Ui.MUTED);
        y += l.headH() + 2;
        Ui.ornament(g, PAD, y, w - PAD);
        y += 3;

        // the players, column after column; what the columns do not need is spread between them
        int list = 0;
        for (int c = 0; c < l.cols(); c++) list += l.colW() + l.nameW()[c];
        int spare = w - 2 * PAD - list - (l.cols() - 1) * GAP;
        int extra = Math.min(12, spare / l.cols());
        int cx = PAD + (spare - extra * l.cols()) / 2;
        for (int c = 0; c < l.cols(); c++) {
            int colW = l.colW() + l.nameW()[c] + extra;
            if (c > 0) g.fill(cx - GAP / 2 - 1, y + 1, cx - GAP / 2, y + l.perCol() * ROW - 1, Ui.BORDER);
            for (int r = 0; r < l.perCol(); r++) {
                int i = c * l.perCol() + r;
                if (i >= rows.size()) break;
                Row row = rows.get(i);
                int ry = y + r * ROW;
                if (row.self()) {
                    // a sprite, not a filled rectangle: a mod that batches the interface's drawing (ImmediatelyFast) draws
                    // rectangles after the sprites of this sheet, and the world's picture of the own row lay under it
                    g.blitSprite(Ui.sprite("tab_self"), cx - 2, ry, colW + 4, ROW - 1);
                    g.fill(cx - 2, ry, cx - 1, ry + ROW - 1, Ui.GOLD);
                }
                // a step towards the viewer: a mod that batches the interface's drawing (ImmediatelyFast) may draw the
                // own row's highlight after the world's picture, and without the step the highlight covered it
                g.pose().pushPose();
                g.pose().translate(0, 0, 1);
                PlayerFaceRenderer.draw(g, row.player().getSkin(), cx, ry, HEAD);
                g.drawString(font, row.badge(), cx + HEAD + 2, ry, 0xFFFFFFFF, true);
                int nx = cx + HEAD + 2 + font.width(row.badge());
                int room = cx + colW - ICON - 3 - nx;
                g.drawString(font, Ui.fit(font, row.name(), room), nx, ry, row.colour(), true);
                if (!row.where().isEmpty()) g.blitSprite(Ui.sprite("world_" + row.where()), cx + colW - ICON, ry, ICON, ICON);
                g.pose().popPose();
            }
            cx += colW + GAP;
        }
        y += l.perCol() * ROW + 3;
        Ui.rule(g, PAD, y, w - PAD);
        y += 4;

        // the foot: who is where, right under the players, and then the running goal with its bar
        boolean named = !l.compact() && font.width(foot[0]) <= w - 2 * PAD;
        worlds(g, font, rows, named ? foot[0] : foot[1], w, y, named);
        if (!info.goal().isEmpty()) {
            y += l.compact() ? 12 : 13;
            MutableComponent title = GoalBar.stage(info.stage()).append(Component.translatableWithFallback("kronwerke.goal." + info.goal() + ".title", info.title()));
            Component state = info.held() ? Component.translatableWithFallback("kronwerke.goal.state.held", "wartet auf das Event")
                    : Component.literal(info.percent() < 0 ? "" : info.percent() + "%");
            int stateW = font.width(state);
            g.drawString(font, Ui.fit(font, title, w - 2 * PAD - stateW - 6), PAD, y, Ui.GOLD, false);
            g.drawString(font, state, w - PAD - stateW, y, info.held() ? Ui.PURPLE : Ui.TEXT, false);
            int colour = info.held() ? Ui.PURPLE : info.stage() >= 0 && info.stage() < Ui.STAGE.length ? Ui.STAGE[info.stage()] : Ui.GOLD;
            Ui.bar(g, PAD, y + 10, w - PAD, l.compact() ? 5 : 7, Math.max(0, info.percent()), colour, !info.held());
        }
    }

    /** The size of small print: half the font's, on whole screen pixels. */
    private static float small(double px) {
        return (float) (Math.max(1, Math.floor(px / 2.0 + 0.5)) / px);
    }

    /** Small print, centred on x. */
    private static void tiny(GuiGraphics g, Font font, String text, float x, int y, float scale, int colour) {
        g.pose().pushPose();
        g.pose().translate(x - font.width(text) * scale / 2f, y, 0f);
        g.pose().scale(scale, scale, 1f);
        g.drawString(font, text, 0, 0, colour, false);
        g.pose().popPose();
    }

    private static void studio(GuiGraphics g, int x, int y, int w, int h, double px) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (w * px <= ELS_W) g.blit(ELCHI_SMALL, x, y, w, h, 0f, 0f, ELS_W, ELS_H, ELS_W, ELS_H);
        else g.blit(ELCHI, x, y, w, h, 0f, 0f, EL_W, EL_H, EL_W, EL_H);
    }

    private static void partner(GuiGraphics g, int x, int y, int w, int h, double px) {
        boolean small = w * px <= TVS_W;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        if (small) g.blit(TAVURU_SMALL, x, y, w, h, 0f, 0f, TVS_W, TVS_H, TVS_W, TVS_H);
        else g.blit(TAVURU, x, y, w, h, 0f, 0f, TV_W, TV_H, TV_W, TV_H);
    }

    private static int[] counts(List<Row> rows) {
        int[] n = new int[WORLDS.length];
        for (Row r : rows) {
            for (int i = 0; i < WORLDS.length; i++) if (WORLDS[i].equals(r.where())) n[i]++;
        }
        return n;
    }

    /**
     * Who is where as text, to measure it: with the worlds' names, and without. The worlds'
     * pictures are drawn in the gaps the line leaves for them (see worlds()).
     */
    private static Component[] footLines(List<Row> rows) {
        int[] n = counts(rows);
        MutableComponent named = Component.translatableWithFallback("kronwerke.tab.online", "%s online", rows.size()).withColor(rgb(Ui.TEXT));
        MutableComponent bare = named.copy();
        for (int i = 0; i < WORLDS.length; i++) {
            if (n[i] == 0) continue;
            named.append(Component.literal(BEFORE + SLOT)).append(Component.translatableWithFallback("kronwerke.tab.world." + WORLDS[i], WORLD_NAMES[i]).withColor(rgb(Ui.MUTED)))
                    .append(Component.literal(" " + n[i]).withColor(rgb(Ui.TEXT)));
            bare.append(Component.literal(BEFORE + SLOT + n[i]).withColor(rgb(Ui.TEXT)));
        }
        return new Component[]{named, bare};
    }

    private static int grade(boolean good, boolean fair) {
        return rgb(good ? Ui.GREEN : fair ? Ui.GOLD : 0xFFf06579);
    }

    private static int rgb(int argb) {
        return argb & 0xFFFFFF;
    }

    /** A chat colour for the dark panel: the dark ones are lifted until they read. */
    private static int readable(int rgb) {
        int r = rgb >> 16 & 255, gr = rgb >> 8 & 255, b = rgb & 255;
        double light = (0.299 * r + 0.587 * gr + 0.114 * b) / 255.0;
        if (light >= 0.45) return rgb;
        double k = Math.min(0.6, (0.45 - light) * 1.6);
        r += (int) ((255 - r) * k);
        gr += (int) ((255 - gr) * k);
        b += (int) ((255 - b) * k);
        return r << 16 | gr << 8 | b;
    }

    /** Who is where: the line in the middle, and each world's picture in the gap before its number. */
    private static void worlds(GuiGraphics g, Font font, List<Row> rows, Component line, int w, int y, boolean named) {
        if (!named && font.width(line) > w - 2 * PAD) {
            // not even the short line fits: the number of players alone
            Component only = Component.translatableWithFallback("kronwerke.tab.online", "%s online", rows.size());
            g.drawString(font, only, (w - font.width(only)) / 2, y, Ui.TEXT, false);
            return;
        }
        int x = (w - font.width(line)) / 2;
        g.drawString(font, line, x, y, 0xFFFFFFFF, false);
        // the pictures sit in the gaps the line left for them
        int[] n = counts(rows);
        int at = x + font.width(Component.translatableWithFallback("kronwerke.tab.online", "%s online", rows.size()));
        int before = font.width(BEFORE), slot = font.width(SLOT);
        for (int i = 0; i < WORLDS.length; i++) {
            if (n[i] == 0) continue;
            at += before;
            g.blitSprite(Ui.sprite("world_" + WORLDS[i]), at + 1, y, ICON, ICON);
            at += slot;
            if (named) at += font.width(Component.translatableWithFallback("kronwerke.tab.world." + WORLDS[i], WORLD_NAMES[i])) + font.width(" ");
            at += font.width(String.valueOf(n[i]));
        }
    }
}
