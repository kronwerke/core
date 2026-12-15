package de.kronwerke.core.client.village;

import java.util.ArrayList;
import java.util.List;

import de.kronwerke.core.Text;
import de.kronwerke.core.client.TabOverlay;
import de.kronwerke.core.client.ui.Heads;
import de.kronwerke.core.client.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The hunt in the corner of the screen, where the followed quest is otherwise: what to do now
 * (step into the train, ride, solve), the next stop, the partner and whether they are there,
 * and the contacts so far. No arrow: the trains bring everybody where they belong. Drawn in
 * the look of Core's windows, small, out of the tab list's way.
 */
final class HuntHud {
    private static final int W = 156, PAD = 6;

    private HuntHud() {
    }

    private static String tr(String key, String fallback, Object... args) {
        return Text.t(key, fallback, args).getString();
    }

    static void draw(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.options.hideGui || mc.getDebugOverlay().showDebugScreen() || TabOverlay.showing()) return;
        // a commentator has the overview and the line of whom they follow instead (client/event/Caster)
        if (!ClientHunt.active() || ClientHunt.caster()) return;
        // a title in the middle of the screen is read first; the corner comes back when it is gone
        if (((de.kronwerke.core.mixin.GuiTitleAccessor) mc.gui).kronwerke$titleTime() > 0) return;
        Font font = mc.font;
        String state = ClientHunt.str("state"), phase = ClientHunt.str("phase");
        List<String> partners = ClientHunt.list("partners");
        String station = ClientHunt.str("station");
        List<Component> lines = new ArrayList<>();
        String status;
        boolean showPartners = false;
        switch (phase.equals("pause") || phase.equals("done") || phase.equals("arrive") ? phase : state) {
            case "pause" -> status = tr("event.hud.pause", "Kurze Pause");
            case "done" -> status = tr("event.hud.open", "Der Schatz ist offen!");
            case "board" -> {
                status = tr("event.hud.board", "Steig in den Zug");
                long in = ClientHunt.left("board_in");
                if (in > 0) lines.add(Component.literal(tr("event.hud.board_in", "Abfahrt spätestens in %s", ClientHunt.clock(in))));
                if (!station.isEmpty()) lines.add(Component.literal(tr("event.hud.next", "Nächster Halt: %s", station)));
                showPartners = true;
            }
            case "ride" -> {
                // in the finale every train goes to the lobby: nobody is looked for any more
                status = ClientHunt.str("phase").equals("finale") ? tr("event.hud.ride_finale", "Im Zug zur Lobby")
                        : partners.isEmpty() ? tr("event.hud.ride_looking", "Im Zug. Ich suche dir einen Partner") : tr("event.hud.ride", "Im Zug");
                if (!station.isEmpty()) lines.add(Component.literal(tr("event.hud.next", "Nächster Halt: %s", station)));
                showPartners = true;
            }
            case "wait" -> {
                status = tr("event.hud.wait", "Angekommen, dein Partner kommt gleich");
                showPartners = true;
            }
            case "together" -> {
                // what to do in one line, where the station says it
                status = ClientHunt.str("goal").isEmpty() ? tr("event.hud.together", "Löst das Rätsel zusammen") : ClientHunt.str("goal");
                if (ClientHunt.num("right_of") > 0) lines.add(Component.literal(tr("event.hud.right", "Geschafft: %s von %s", ClientHunt.num("right"), ClientHunt.num("right_of"))));
                lines.add(Component.translatableWithFallback("kronwerke.event.hud.book", "Dein Teil steht im Buch (Taste %s)", Component.keybind("key.kronwerke.journal")));
                long hint = ClientHunt.left("hint_in");
                if (ClientHunt.has("hint")) lines.add(Component.literal(tr("event.hud.hint_taken", "Der Tipp steht im Buch")));
                else if (ClientHunt.bool("hint_ready")) lines.add(Component.literal(tr("event.hud.hint_ready", "Ein Tipp liegt bereit")));
                else if (hint > 0) lines.add(Component.literal(tr("event.hud.hint_in", "Tipp in %s", ClientHunt.clock(hint))));
                if (ClientHunt.left("skip_in") == 0) lines.add(Component.literal(tr("event.hud.skip", "Hängt ihr fest? Im Buch: Weiterfahren")));
                showPartners = true;
            }
            case "free" -> status = tr("event.hud.free", "Ich suche dir einen Partner");
            case "finale" -> {
                status = tr("event.hud.finale", "Bring dein Stück zum Schatz");
                if (!ClientHunt.str("word").isEmpty()) lines.add(Component.literal(tr("event.hud.word", "Dein Stück: %s", ClientHunt.str("word"))));
                lines.add(Component.literal(tr("event.hud.missing", "Es fehlen noch %s", ClientHunt.num("missing"))));
            }
            case "delivered" -> {
                status = tr("event.hud.delivered", "Dein Stück ist beim Schatz");
                lines.add(Component.literal(tr("event.hud.missing", "Es fehlen noch %s", ClientHunt.num("missing"))));
            }
            case "arrive" -> status = tr("event.hud.arrive", "Gleich geht es los");
            default -> status = "";
        }
        int contentW = W - 2 * PAD;
        List<FormattedCharSequence> statusLines = font.split(Component.literal(status), contentW);
        List<List<FormattedCharSequence>> extra = new ArrayList<>();
        int rows = 0;
        for (Component c : lines) {
            List<FormattedCharSequence> l = font.split(c, contentW);
            extra.add(l);
            rows += l.size();
        }
        int partnerRows = showPartners ? partners.size() : 0;
        int h = PAD + 10 + 5 + statusLines.size() * 10 + 2 + rows * 10 + partnerRows * 12 + PAD;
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
        for (FormattedCharSequence l : statusLines) {
            g.drawString(font, l, x, y, Ui.TEXT, false);
            y += 10;
        }
        y += 2;
        for (List<FormattedCharSequence> l : extra) {
            for (FormattedCharSequence s : l) {
                g.drawString(font, s, x, y, Ui.MUTED, false);
                y += 10;
            }
        }
        if (partnerRows > 0) {
            List<String> there = ClientHunt.list("there");
            for (String name : partners) {
                Heads.face(g, name, x, y + 1, 8, Ui.HOVER);
                int nx = x + 12;
                String right = there.contains(name) ? tr("event.hud.there", "ist da") : "";
                int rw = font.width(right);
                g.drawString(font, Ui.fit(font, name, x0 + W - PAD - nx - rw - 6), nx, y + 1, Ui.CYAN, false);
                if (!right.isEmpty()) g.drawString(font, right, x0 + W - PAD - rw, y + 1, Ui.GREEN, false);
                y += 12;
            }
        }
        g.pose().popPose();
    }
}
