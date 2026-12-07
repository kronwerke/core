package de.kronwerke.core.client.village;

import java.util.ArrayList;
import java.util.List;

import com.mojang.math.Axis;

import de.kronwerke.core.Text;
import de.kronwerke.core.client.TabOverlay;
import de.kronwerke.core.client.ui.Heads;
import de.kronwerke.core.client.ui.Ui;
import de.kronwerke.core.event.EventNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * The hunt in the corner of the screen, where the followed quest is otherwise: what to do now,
 * an arrow to the station (or the treasure) with how far it is, the partner with an arrow of
 * their own, and the contacts so far. While a little task is looked for there is no arrow,
 * only how warm it is. Drawn in the look of Core's windows, small, out of the tab list's way.
 */
final class HuntHud {
    private static final int W = 156, PAD = 6;
    private static final int[] HEAT = {Ui.CYAN, 0xFF8bb6dc, 0xFFa8d0c0, 0xFFe5b451, 0xFFf0904a, 0xFFf06579};

    private HuntHud() {
    }

    private static String tr(String key, String fallback, Object... args) {
        return Text.t(key, fallback, args).getString();
    }

    static void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen() || TabOverlay.showing()) return;
        if (!ClientHunt.active()) return;
        // a title in the middle of the screen is read first; the corner comes back when it is gone
        if (((de.kronwerke.core.mixin.GuiTitleAccessor) mc.gui).kronwerke$titleTime() > 0) return;
        Font font = mc.font;
        String state = ClientHunt.str("state"), phase = ClientHunt.str("phase");
        EventNet.Marks marks = ClientHunt.marks();
        List<String> partners = ClientHunt.list("partners");
        List<Component> lines = new ArrayList<>();
        boolean arrow = false;
        int heat = 0;
        String status;
        switch (phase.equals("pause") || phase.equals("done") || phase.equals("arrive") ? phase : state) {
            case "pause" -> status = tr("event.hud.pause", "Kurze Pause");
            case "done" -> status = tr("event.hud.open", "Der Schatz ist offen!");
            case "travel" -> {
                // the arrow comes a while after the clue, so the place riddle is read; until then no arrow and no distance
                long wait = ClientHunt.left("arrow_in");
                arrow = ClientHunt.bool("arrow") || wait == 0;
                status = arrow ? tr("event.hud.travel", "Auf zu deiner Station") : tr("event.hud.read", "Lies deinen Hinweis");
                if (!arrow) lines.add(Component.translatableWithFallback("kronwerke.event.hud.read_key", "Im Buch: Taste %s", Component.keybind("key.kronwerke.journal")));
            }
            case "wait" -> {
                status = tr("event.hud.wait", "Du bist da, warte kurz");
                arrow = false;
            }
            case "together" -> {
                status = tr("event.hud.together", "Löst das Rätsel zusammen");
                lines.add(Component.translatableWithFallback("kronwerke.event.hud.book", "Dein Teil steht im Buch (Taste %s)", Component.keybind("key.kronwerke.journal")));
                long hint = ClientHunt.left("hint_in");
                if (ClientHunt.has("hint")) lines.add(Component.literal(tr("event.hud.hint_taken", "Der Tipp steht im Buch")));
                else if (ClientHunt.bool("hint_ready")) lines.add(Component.literal(tr("event.hud.hint_ready", "Ein Tipp liegt bereit")));
                else if (hint > 0) lines.add(Component.literal(tr("event.hud.hint_in", "Tipp in %s", ClientHunt.clock(hint))));
            }
            case "solo" -> {
                status = tr("event.hud.solo", "Such, was hier versteckt ist");
                heat = marks == null ? 0 : marks.heat();
            }
            case "free" -> status = tr("event.hud.free", "Ich suche dir einen Partner");
            case "finale" -> {
                status = tr("event.hud.finale", "Bring dein Stück zum Schatz");
                arrow = true;
                if (!ClientHunt.str("word").isEmpty()) lines.add(Component.literal(tr("event.hud.word", "Dein Stück: %s", ClientHunt.str("word"))));
            }
            case "delivered" -> {
                status = tr("event.hud.delivered", "Dein Stück ist beim Schatz");
                lines.add(Component.literal(tr("event.hud.missing", "Es fehlen noch %s", ClientHunt.num("missing"))));
            }
            case "arrive" -> status = tr("event.hud.arrive", "Gleich geht es los");
            default -> status = "";
        }
        if (state.equals("finale")) lines.add(Component.literal(tr("event.hud.missing", "Es fehlen noch %s", ClientHunt.num("missing"))));
        String dim = mc.player.level().dimension().location().toString();
        boolean target = arrow && marks != null && !marks.dim().isEmpty();
        boolean here = target && marks.dim().equals(dim);
        double dist = here ? Math.hypot(marks.x() - mc.player.getX(), marks.z() - mc.player.getZ()) : 0;

        int contentW = W - 2 * PAD;
        List<FormattedCharSequence> statusLines = font.split(Component.literal(status), target ? contentW - 28 : contentW);
        List<List<FormattedCharSequence>> extra = new ArrayList<>();
        int rows = 0;
        for (Component c : lines) {
            List<FormattedCharSequence> l = font.split(c, contentW);
            extra.add(l);
            rows += l.size();
        }
        int arrowH = target ? Math.max(24, statusLines.size() * 10 + 12) : statusLines.size() * 10;
        int partnerRows = (state.equals("travel") || state.equals("wait") || state.equals("together")) ? partners.size() : 0;
        int h = PAD + 10 + 5 + arrowH + 2 + rows * 10 + (heat > 0 ? 14 : 0) + partnerRows * 12 + PAD;
        int x0 = g.guiWidth() - W - 4, y0 = Math.max(24, g.guiHeight() * 28 / 100);

        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        g.blitSprite(Ui.INSET, x0, y0, W, h);
        g.blitSprite(Ui.sprite("tab_self"), x0, y0 + 2, 2, h - 4);
        g.pose().translate(0, 0, 1);
        g.fill(x0, y0 + 2, x0 + 1, y0 + h - 2, Ui.CYAN);
        int x = x0 + PAD + 1, y = y0 + PAD - 1;
        String title = ClientHunt.str("title");
        String contacts = tr("event.hud.contacts", "Kontakte %s", Math.max(0, ClientHunt.num("contacts")));
        int cw = font.width(contacts);
        g.drawString(font, Ui.fit(font, title, contentW - cw - 6), x, y, Ui.GOLD, false);
        g.drawString(font, contacts, x0 + W - PAD - cw, y, Ui.CYAN, false);
        y += 10;
        Ui.ornament(g, x, y + 1, x0 + W - PAD);
        y += 5;
        if (target) {
            int cx = x + 11, cy = y + arrowH / 2;
            if (here) {
                pointer(g, cx, cy, bearing(mc, marks.x(), marks.z()), 18, Ui.GOLD);
            } else {
                g.drawString(font, "?", cx - 2, cy - 4, Ui.MUTED, false);
            }
            int ty = y + (arrowH - statusLines.size() * 10 - 10) / 2;
            for (FormattedCharSequence l : statusLines) {
                g.drawString(font, l, x + 28, ty, Ui.TEXT, false);
                ty += 10;
            }
            String far = here ? Math.round(dist) + " m" : tr("event.hud.elsewhere", "in einer anderen Welt");
            g.drawString(font, far, x + 28, ty, Ui.GOLD_LIGHT, false);
        } else {
            int ty = y;
            for (FormattedCharSequence l : statusLines) {
                g.drawString(font, l, x, ty, Ui.TEXT, false);
                ty += 10;
            }
        }
        y += arrowH + 2;
        for (List<FormattedCharSequence> l : extra) {
            for (FormattedCharSequence s : l) {
                g.drawString(font, s, x, y, Ui.MUTED, false);
                y += 10;
            }
        }
        if (heat > 0) {
            String[] words = {"", tr("event.heat.1", "eiskalt"), tr("event.heat.2", "kalt"), tr("event.heat.3", "lau"), tr("event.heat.4", "warm"), tr("event.heat.5", "heiß")};
            g.drawString(font, words[heat], x, y + 2, HEAT[heat], false);
            int bx = x + 40, bw = (x0 + W - PAD - bx - 8) / 5;
            for (int i = 1; i <= 5; i++) g.fill(bx + (i - 1) * (bw + 2), y + 3, bx + (i - 1) * (bw + 2) + bw, y + 9, i <= heat ? HEAT[i] : Ui.TRACK);
            y += 14;
        }
        if (partnerRows > 0 && marks != null) {
            List<String> there = ClientHunt.list("there");
            for (String name : partners) {
                Heads.face(g, name, x, y + 1, 8, Ui.HOVER);
                int nx = x + 12;
                EventNet.Mark m = null;
                for (EventNet.Mark k : marks.partners()) if (k.name().equals(name)) m = k;
                String right;
                boolean near = false;
                if (there.contains(name) && state.equals("together")) right = "";
                else if (m == null) right = "";
                else if (!m.dim().equals(dim)) right = tr("event.hud.elsewhere_short", "woanders");
                else {
                    double d = Math.hypot(m.x() - mc.player.getX(), m.z() - mc.player.getZ());
                    near = d < 6;
                    right = near ? tr("event.hud.near", "bei dir") : Math.round(d) + " m";
                }
                int rw = font.width(right);
                g.drawString(font, Ui.fit(font, name, x0 + W - PAD - nx - rw - 16), nx, y + 1, Ui.CYAN, false);
                if (!right.isEmpty()) g.drawString(font, right, x0 + W - PAD - rw, y + 1, near ? Ui.GREEN : Ui.MUTED, false);
                if (m != null && m.dim().equals(dim) && !near && !right.isEmpty()) pointer(g, x0 + W - PAD - rw - 7, y + 5, bearing(mc, m.x(), m.z()), 9, Ui.CYAN);
                y += 12;
            }
        }
        g.pose().popPose();
    }

    /** How far to turn to face the point: 0 straight ahead, positive to the right, in degrees. */
    private static float bearing(Minecraft mc, double tx, double tz) {
        double dx = tx - mc.player.getX(), dz = tz - mc.player.getZ();
        float yaw = (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG);
        return Mth.wrapDegrees(yaw - mc.player.getYRot());
    }

    /** An arrow of size pixels pointing up, turned by deg around its middle. */
    private static void pointer(GuiGraphics g, int cx, int cy, float deg, int size, int colour) {
        g.pose().pushPose();
        g.pose().translate(cx + 0.5f, cy + 0.5f, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(deg));
        int half = size / 2, head = Math.max(3, size * 5 / 12);
        // the shaft, then the head row by row, a shade at its back so it reads on snow
        g.fill(-1, -half + head - 1, 1, half, Ui.SHADOW);
        g.fill(-1, -half + head - 1, 1, half - 1, colour);
        for (int i = 0; i < head; i++) {
            int w = Math.max(1, i * half / head);
            g.fill(-w - 1, -half + i, w + 1, -half + i + 1, Ui.SHADOW);
            g.fill(-w, -half + i, w, -half + i + 1, colour);
        }
        g.pose().popPose();
    }
}
