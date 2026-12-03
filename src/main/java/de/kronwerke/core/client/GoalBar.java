package de.kronwerke.core.client;

import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

/**
 * The goal's boss bar as a picture of its own: a gold crown with points of ice on a forged
 * bar, wings of ice at its ends, crystals on top and icicles below (tools/textures/hud.py
 * holds every pixel). The bar fills in the colour of the goal's stage, a light runs over the
 * filling and the ice glints now and then. Below it stand the stage, the goal's name and how
 * far it is.
 *
 * The picture is drawn at half the interface's size, on whole screen pixels: it has the
 * detail of a large picture and takes about the room of an ordinary boss bar.
 *
 * The server still sends an ordinary boss bar; a bar is taken for the goal's by its name,
 * which is the translation key of a goal's title. Every other boss bar stays as it is.
 */
public final class GoalBar {
    private static final ResourceLocation ART = ResourceLocation.fromNamespaceAndPath("kronwerke", "textures/gui/hud/goalbar.png");
    private static final ResourceLocation FILL = ResourceLocation.fromNamespaceAndPath("kronwerke", "textures/gui/hud/goalbar_fill.png");
    // the numbers of tools/textures/hud.py
    private static final int W = 300, H = 58, WIN_Y = 25, WIN_H = 5;
    private static final int[][] SEG = {{47, 123}, {177, 253}};
    private static final int FILL_W = 152, FILL_H = 35, EMPTY_ROW = 6, HELD_ROW = 5;
    /** Where the ice glints now and then: x, y, how long one round takes in ms, where in the round it starts. */
    private static final int[][] GLINTS = {{150, 28, 4100, 0}, {150, 46, 5300, 1700}, {149, 2, 7300, 5200}, {2, 23, 4700, 2600}, {297, 23, 5900, 800},
            {12, 44, 6700, 4000}, {287, 44, 6100, 3100}, {136, 28, 8300, 6000}, {164, 28, 7900, 2200}};

    private GoalBar() {
    }

    private static String goalOf(Component name) {
        if (name.getContents() instanceof TranslatableContents t && t.getKey().startsWith("kronwerke.goal.") && t.getKey().endsWith(".title")) {
            return t.getKey().substring("kronwerke.goal.".length(), t.getKey().length() - ".title".length());
        }
        return null;
    }

    /** "Stufe 2: " before a goal's name, or nothing while the server has not said which stage it is. */
    public static MutableComponent stage(int stage) {
        return stage < 0 ? Component.empty() : Component.translatableWithFallback("kronwerke.goal.stage", "Stufe %s: ", stage + 1);
    }

    /** How large one pixel of the picture is, in interface pixels: half of one, on whole screen pixels. */
    private static float pixel(double guiScale) {
        return (float) (Math.max(1, Math.floor(guiScale / 2.0 + 0.5)) / guiScale);
    }

    public static void onBar(CustomizeGuiOverlayEvent.BossEventProgress e) {
        LerpingBossEvent bar = e.getBossEvent();
        String goal = goalOf(bar.getName());
        if (goal == null) return;
        e.setCanceled(true);
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = e.getGuiGraphics();
        Font font = mc.font;
        double guiScale = mc.getWindow().getGuiScale();
        float s = pixel(guiScale);
        int mid = e.getX() + 91, top = e.getY() - 10;
        boolean held = bar.getColor() == BossEvent.BossBarColor.PURPLE;
        int stage = TabOverlay.stageOf(goal);
        int row = held ? HELD_ROW : stage >= 0 && stage < 5 ? stage : 1;
        float progress = Mth.clamp(bar.getProgress(), 0f, 1f);
        long now = Util.getMillis();

        g.pose().pushPose();
        // the left edge on a whole screen pixel, so every pixel of the picture is the same size
        g.pose().translate(Math.round((mid - W * s / 2f) * guiScale) / guiScale, top, 0);
        g.pose().scale(s, s, 1f);

        // the filling behind the picture's two windows
        int done = Math.round(FILL_W * progress), off = 0;
        for (int[] seg : SEG) {
            int len = seg[1] - seg[0];
            g.blit(FILL, seg[0], WIN_Y, len, WIN_H, off, EMPTY_ROW * WIN_H, len, WIN_H, FILL_W, FILL_H);
            int got = Mth.clamp(done - off, 0, len);
            if (got > 0) {
                g.blit(FILL, seg[0], WIN_Y, got, WIN_H, off, row * WIN_H, got, WIN_H, FILL_W, FILL_H);
                if (!held) {
                    // a light runs over what is filled
                    int at = (int) ((now % 3600) * (FILL_W + 40) / 3600) - 20 - off;
                    for (int i = 0; i < 6; i++) {
                        int sx = at + i - (i / 2);
                        if (sx >= 0 && sx < got) g.fill(seg[0] + sx, WIN_Y + (i % 2 == 0 ? 0 : 2), seg[0] + sx + 1, WIN_Y + (i % 2 == 0 ? 3 : WIN_H), 0x50FFFFFF);
                    }
                }
                // the last filled pixel of the bar glows
                if (done < FILL_W && done - off <= len) g.fill(seg[0] + got - 1, WIN_Y, seg[0] + got, WIN_Y + WIN_H, 0xB0FFFFFF);
            }
            off += len;
        }
        g.blit(ART, 0, 0, W, H, 0f, 0f, W, H, W, H);

        // glints on the ice
        for (int[] p : GLINTS) {
            float t = ((now + p[3]) % p[2]) / 700f;
            if (t >= 1f) continue;
            float a = Mth.sin(t * Mth.PI);
            int core = (int) (a * 255), arm = (int) (a * 150);
            if (core < 8) continue;
            plus(g, p[0], p[1], 0, core);
            if (arm >= 8) plus(g, p[0], p[1], 1, arm);
            if (a > 0.8f) plus(g, p[0], p[1], 2, arm);
        }
        g.pose().popPose();

        // the stage, the name and the state, as the server words them
        int below = top + Mth.ceil(H * s) + 2;
        MutableComponent title = stage(stage).withStyle(ChatFormatting.GOLD).append(bar.getName());
        g.drawString(font, title, mid - font.width(title) / 2, below, 0xFFFFFFFF, true);
        e.setIncrement(Mth.ceil(H * s) + 2 + 12);
    }

    /** One ring of a glint: the middle pixel (0) or the four pixels at that distance from it. */
    private static void plus(GuiGraphics g, int x, int y, int r, int alpha) {
        int c = (alpha << 24) | 0xFFFFFF;
        if (r == 0) {
            g.fill(x, y, x + 1, y + 1, c);
            return;
        }
        g.fill(x - r, y, x - r + 1, y + 1, c);
        g.fill(x + r, y, x + r + 1, y + 1, c);
        g.fill(x, y - r, x + 1, y - r + 1, c);
        g.fill(x, y + r, x + 1, y + r + 1, c);
    }
}
