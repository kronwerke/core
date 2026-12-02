package de.kronwerke.core.client;

import de.kronwerke.core.client.ui.Ui;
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
 * The goal's boss bar as a picture of its own: the ice crown of the logo on a steel bar with
 * crystal ends, snow and icicles (tools/textures/hud.py draws it). The bar fills in the
 * colour of the goal's stage, the shield under the crown carries the per cent, and the
 * goal's name stands below for a while whenever something changed.
 *
 * The server still sends an ordinary boss bar; a bar is taken for the goal's by its name,
 * which is the translation key of a goal's title. Every other boss bar stays as it is.
 */
public final class GoalBar {
    private static final ResourceLocation ART = ResourceLocation.fromNamespaceAndPath("kronwerke", "textures/gui/hud/goalbar.png");
    private static final ResourceLocation FILL = ResourceLocation.fromNamespaceAndPath("kronwerke", "textures/gui/hud/goalbar_fill.png");
    // the numbers of tools/textures/hud.py
    private static final int W = 272, H = 46, WIN_Y = 21, WIN_H = 5;
    private static final int[][] SEG = {{36, 116}, {156, 236}};
    private static final int FILL_W = 160, FILL_H = 35, EMPTY_ROW = 6, HELD_ROW = 5;
    /** Where the art glints now and then: x, y, how long one round takes in ms, where in the round it starts. */
    private static final int[][] GLINTS = {{136, 21, 4100, 0}, {117, 6, 5300, 1700}, {155, 6, 6100, 3900}, {20, 4, 4700, 2600}, {251, 4, 5900, 800}, {136, 2, 7300, 5200}};
    private static final long NAME_FOR = 9000, NAME_FADE = 1200;

    private static String shown = "";
    private static long shownAt;

    private GoalBar() {
    }

    public static void forget() {
        shown = "";
    }

    private static String goalOf(Component name) {
        if (name.getContents() instanceof TranslatableContents t && t.getKey().startsWith("kronwerke.goal.") && t.getKey().endsWith(".title")) {
            return t.getKey().substring("kronwerke.goal.".length(), t.getKey().length() - ".title".length());
        }
        return null;
    }

    public static void onBar(CustomizeGuiOverlayEvent.BossEventProgress e) {
        LerpingBossEvent bar = e.getBossEvent();
        String goal = goalOf(bar.getName());
        if (goal == null) return;
        e.setCanceled(true);
        Minecraft mc = Minecraft.getInstance();
        GuiGraphics g = e.getGuiGraphics();
        Font font = mc.font;
        int x = e.getX() + 91 - W / 2, y = e.getY() - 10;
        boolean held = bar.getColor() == BossEvent.BossBarColor.PURPLE;
        int stage = TabOverlay.stageOf(goal);
        int row = held ? HELD_ROW : stage >= 0 && stage < 5 ? stage : 1;
        float progress = Mth.clamp(bar.getProgress(), 0f, 1f);
        long now = Util.getMillis();

        // the filling behind the picture's two windows
        int total = FILL_W, done = Math.round(total * progress), off = 0;
        for (int[] seg : SEG) {
            int len = seg[1] - seg[0];
            g.blit(FILL, x + seg[0], y + WIN_Y, len, WIN_H, off, EMPTY_ROW * WIN_H, len, WIN_H, FILL_W, FILL_H);
            int got = Mth.clamp(done - off, 0, len);
            if (got > 0) {
                g.blit(FILL, x + seg[0], y + WIN_Y, got, WIN_H, off, row * WIN_H, got, WIN_H, FILL_W, FILL_H);
                // a light runs over what is filled, and its front edge glows
                if (!held) {
                    int at = (int) ((now % 3600) * (total + 40) / 3600) - 20 - off;
                    for (int i = 0; i < 6; i++) {
                        int sx = at + i - (i / 2);
                        if (sx >= 0 && sx < got) g.fill(x + seg[0] + sx, y + WIN_Y + (i % 2 == 0 ? 0 : 2), x + seg[0] + sx + 1, y + WIN_Y + (i % 2 == 0 ? 3 : WIN_H), 0x50FFFFFF);
                    }
                }
                // the last filled pixel of the bar is in this window
                if (done < total && done - off <= len) g.fill(x + seg[0] + got - 1, y + WIN_Y, x + seg[0] + got, y + WIN_Y + WIN_H, 0xB0FFFFFF);
            }
            off += len;
        }
        g.blit(ART, x, y, W, H, 0f, 0f, W, H, W, H);

        // glints on the ice
        for (int[] s : GLINTS) {
            float t = ((now + s[3]) % s[2]) / 700f;
            if (t >= 1f) continue;
            float a = Mth.sin(t * Mth.PI);
            int core = ((int) (a * 255) << 24) | 0xFFFFFF, arm = ((int) (a * 150) << 24) | 0xFFFFFF;
            int gx = x + s[0], gy = y + s[1];
            if ((core >>> 24) < 8) continue;
            g.fill(gx, gy, gx + 1, gy + 1, core);
            if ((arm >>> 24) >= 8) {
                g.fill(gx - 1, gy, gx, gy + 1, arm);
                g.fill(gx + 1, gy, gx + 2, gy + 1, arm);
                g.fill(gx, gy - 1, gx + 1, gy, arm);
                g.fill(gx, gy + 1, gx + 1, gy + 2, arm);
            }
            if (a > 0.8f) {
                g.fill(gx - 2, gy, gx - 1, gy + 1, arm);
                g.fill(gx + 2, gy, gx + 3, gy + 1, arm);
                g.fill(gx, gy - 2, gx + 1, gy - 1, arm);
                g.fill(gx, gy + 2, gx + 1, gy + 3, arm);
            }
        }

        // the per cent on the shield
        String percent = Math.round(progress * 100) + "%";
        g.drawString(font, percent, x + W / 2 - font.width(percent) / 2 + 1, y + 29, held ? Ui.PURPLE : Ui.TEXT, true);

        // the name below: always while the goal waits for its event, else for a while after a change
        Component name = bar.getName();
        MutableComponent title = MutableComponent.create(name.getContents()).withStyle(name.getStyle());
        String state = name.getSiblings().isEmpty() ? "" : name.getSiblings().get(0).getString().trim();
        boolean plain = state.isEmpty() || state.matches("\\d+%");
        if (!plain) title.append(Component.literal("  ")).append(name.getSiblings().get(0).copy());
        String key = goal + "|" + state;
        if (!key.equals(shown)) {
            shown = key;
            shownAt = now;
        }
        long age = now - shownAt;
        float alpha = !plain ? 1f : age < NAME_FOR ? 1f : age < NAME_FOR + NAME_FADE ? 1f - (age - NAME_FOR) / (float) NAME_FADE : 0f;
        int a = (int) (alpha * 255);
        if (a >= 8) g.drawString(font, title, x + W / 2 - font.width(title) / 2, y + H + 1, (a << 24) | 0xFFFFFF, true);

        e.setIncrement(H + 12);
    }
}
