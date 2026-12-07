package de.kronwerke.core.client.village;

import java.util.ArrayList;
import java.util.List;

import de.kronwerke.core.client.TabOverlay;
import de.kronwerke.core.client.ui.Ui;
import de.kronwerke.core.net.Switches;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The followed quest on the screen's right edge: its name, its tasks with how far they are,
 * and where to go when everything is done. Drawn in the look of Core's windows, small, and
 * out of the way of the tab list. A server can leave it off (Switches.QUEST_TRACKER); the
 * journal shows the same.
 */
final class QuestTracker {
    private static final int MIN_W = 112, MAX_W = 200, PAD = 6;

    private QuestTracker() {
    }

    static void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen() || TabOverlay.showing()) return;
        if (!Switches.on(Switches.QUEST_TRACKER) || ClientHunt.active()) return;
        ClientVillage.View view = ClientVillage.view();
        if (view.followed().isEmpty()) return;
        ClientVillage.Quest q = ClientVillage.quest(view.followed());
        ClientVillage.Villager v = ClientVillage.villagerOf(view.followed());
        if (q == null || v == null || q.done()) return;
        Font font = mc.font;
        boolean back = q.ready() && !q.auto();
        Component backLine = Component.translatableWithFallback("kronwerke.village.tracker.back", "Zurück zu: %s", v.name());
        // as wide as what it says, within what the screen's edge can spare
        String who = v.name();
        int need = font.width(q.title()) + 8 + font.width(who);
        for (ClientVillage.Task t : q.tasks()) need = Math.max(need, 9 + font.width(t.label()) + (t.need() > 1 ? 4 + font.width(t.need() + "/" + t.need()) : 0));
        if (back) need = Math.max(need, font.width(backLine));
        final int W = Math.max(MIN_W, Math.min(Math.min(MAX_W, g.guiWidth() * 9 / 20), need + 2 * PAD + 1));
        // a task's line that is wider than the edge can spare is broken, not cut: a place's coordinates are in it
        List<List<FormattedCharSequence>> lines = new ArrayList<>();
        int rows = 0;
        for (ClientVillage.Task t : q.tasks()) {
            int cw = t.need() > 1 ? font.width(t.have() + "/" + t.need()) : 0;
            List<FormattedCharSequence> l = font.split(t.label(), W - 2 * PAD - 9 - (cw > 0 ? cw + 4 : 0));
            lines.add(l);
            rows += Math.max(1, l.size());
        }
        int h = PAD + 10 + 5 + rows * 10 + (back ? 11 : 0) + PAD - 1;
        int x0 = g.guiWidth() - W - 4, y0 = Math.max(24, g.guiHeight() * 28 / 100);

        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        // sprites, not filled rectangles: a mod that batches the interface's drawing draws rectangles after them
        g.blitSprite(Ui.INSET, x0, y0, W, h);
        g.blitSprite(Ui.sprite("tab_self"), x0, y0 + 2, 2, h - 4);
        g.pose().translate(0, 0, 1);
        g.fill(x0, y0 + 2, x0 + 1, y0 + h - 2, Ui.GOLD);
        int x = x0 + PAD + 1, y = y0 + PAD - 1;
        // the villager's name beside the title where both fit whole: a cut name says nothing, and the journal has it
        int whoW = font.width(who);
        boolean showWho = font.width(q.title()) + 8 + whoW <= W - 2 * PAD;
        g.drawString(font, Ui.fit(font, q.title(), W - 2 * PAD), x, y, Ui.GOLD, false);
        if (showWho) g.drawString(font, who, x0 + W - PAD - whoW, y, Ui.DIM, false);
        y += 10;
        Ui.ornament(g, x, y + 1, x0 + W - PAD);
        y += 5;
        for (int i = 0; i < q.tasks().size(); i++) {
            ClientVillage.Task t = q.tasks().get(i);
            String count = t.need() > 1 ? t.have() + "/" + t.need() : "";
            int cw = font.width(count);
            int colour = t.done() ? Ui.GREEN : Ui.TEXT;
            mark(g, x, y + 1, t.done());
            if (cw > 0) g.drawString(font, count, x0 + W - PAD - cw, y, colour, false);
            for (FormattedCharSequence line : lines.get(i)) {
                g.drawString(font, line, x + 9, y, t.done() ? Ui.MUTED : Ui.TEXT, false);
                y += 10;
            }
            if (lines.get(i).isEmpty()) y += 10;
        }
        if (back) g.drawString(font, Ui.fit(font, backLine, W - 2 * PAD), x, y + 1, Ui.GOLD_LIGHT, false);
        g.pose().popPose();
    }

    /** A task's mark, six pixels: an open square, or a green tick when it is done. */
    static void mark(GuiGraphics g, int x, int y, boolean done) {
        if (!done) {
            g.fill(x, y, x + 6, y + 6, Ui.DIM);
            g.fill(x + 1, y + 1, x + 5, y + 5, Ui.SHADOW);
            return;
        }
        int c = Ui.GREEN;
        g.fill(x, y + 3, x + 1, y + 4, c);
        g.fill(x + 1, y + 4, x + 2, y + 5, c);
        g.fill(x + 2, y + 5, x + 3, y + 6, c);
        g.fill(x + 3, y + 4, x + 4, y + 5, c);
        g.fill(x + 4, y + 3, x + 5, y + 4, c);
        g.fill(x + 5, y + 2, x + 6, y + 3, c);
        g.fill(x + 6, y + 1, x + 7, y + 2, c);
    }
}
