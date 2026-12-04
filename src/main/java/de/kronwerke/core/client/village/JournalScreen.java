package de.kronwerke.core.client.village;

import java.util.ArrayList;
import java.util.List;

import de.kronwerke.core.client.ui.KwScreen;
import de.kronwerke.core.client.ui.Ui;
import de.kronwerke.core.village.VillageNet;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The journal: on the left the villagers the player knows with their running and finished
 * quests, on the right the chosen quest with its tasks, how far each is, and what it gives.
 * The foot holds the player's points, lasting effects and what is unlocked. A running quest
 * can be followed from here; the tracker on the screen's edge then shows it.
 *
 * It only shows what the server last said (ClientVillage.view) and is drawn anew from it
 * every frame, so it moves while it is open.
 */
public final class JournalScreen extends KwScreen {
    private static final int LIST_W = 138, ROW = 12, HEAD_ROW = 15;

    private String villager, quest = "";
    private boolean picked;
    private int listScroll, pageScroll, listHeight, pageHeight;
    /** Where the mouse can click, worked out while drawing: x0, y0, x1, y1 and what it picks. */
    private final List<Object[]> spots = new ArrayList<>();
    private int followX0, followY0, followX1, followY1;
    private boolean canFollow;

    /** At a villager's page (its kind), or with an empty name at the followed quest. */
    public JournalScreen(String villager) {
        super(Component.translatableWithFallback("kronwerke.village.journal", "Tagebuch"));
        this.villager = villager;
    }

    @Override
    protected int panelWidth() {
        return 430;
    }

    @Override
    protected int panelHeight() {
        return 252;
    }

    /** What is shown before the player picked anything: the followed quest, or the villager's first running one. */
    private void choose(ClientVillage.View view) {
        if (picked) return;
        if (villager.isEmpty()) {
            ClientVillage.Villager v = ClientVillage.villagerOf(view.followed());
            if (v != null) {
                villager = v.kind();
                quest = view.followed();
                return;
            }
            if (!view.villagers().isEmpty()) villager = view.villagers().get(0).kind();
        }
        for (ClientVillage.Villager v : view.villagers()) {
            if (!v.kind().equals(villager)) continue;
            quest = "";
            for (ClientVillage.Quest q : v.quests()) {
                if (q.id().equals(view.followed()) || quest.isEmpty()) quest = q.id();
            }
            if (!v.quests().isEmpty() && !v.quests().get(0).done() && !v.quests().stream().anyMatch(q -> q.id().equals(view.followed()))) quest = v.quests().get(0).id();
        }
    }

    @Override
    protected void drawContent(GuiGraphics g, int mouseX, int mouseY, float partial) {
        ClientVillage.View view = ClientVillage.view();
        choose(view);
        spots.clear();
        canFollow = false;
        int x0 = left + 10, y0 = top + HEAD + 6, y1 = top + h - 30;
        int px0 = x0 + LIST_W + 6, px1 = left + w - 10;
        Ui.inset(g, x0, y0, x0 + LIST_W, y1);
        Ui.inset(g, px0, y0, px1, y1);

        if (view.villagers().isEmpty()) {
            String none = tr("village.journal.none", "Du kennst noch niemanden im Dorf.");
            String hint = tr("village.journal.none_hint", "Sprich die Leute an: ein Rechtsklick genügt.");
            g.drawString(font, none, px0 + (px1 - px0 - font.width(none)) / 2, y0 + 60, Ui.TEXT, false);
            g.drawString(font, hint, px0 + (px1 - px0 - font.width(hint)) / 2, y0 + 74, Ui.MUTED, false);
        } else {
            list(g, view, x0, y0, y1, mouseX, mouseY);
            page(g, view, px0, y0, px1, y1, mouseX, mouseY);
        }
        foot(g, view, x0, y1 + 7, px1, mouseX, mouseY);
    }

    // ---- the villagers and their quests ----

    private void list(GuiGraphics g, ClientVillage.View view, int x0, int y0, int y1, int mouseX, int mouseY) {
        listScroll = Math.max(0, Math.min(listScroll, Math.max(0, listHeight - (y1 - y0 - 8))));
        g.enableScissor(x0 + 2, y0 + 3, x0 + LIST_W - 2, y1 - 3);
        int y = y0 + 5 - listScroll;
        boolean inside = in(mouseX, mouseY, x0, y0 + 3, x0 + LIST_W, y1 - 3);
        for (ClientVillage.Villager v : view.villagers()) {
            boolean chosen = v.kind().equals(villager) && quest.isEmpty();
            boolean over = inside && in(mouseX, mouseY, x0 + 3, y, x0 + LIST_W - 3, y + HEAD_ROW - 2);
            if (chosen || over) g.blitSprite(Ui.sprite("tab_self"), x0 + 3, y, LIST_W - 6, HEAD_ROW - 2);
            if (chosen) g.fill(x0 + 3, y, x0 + 4, y + HEAD_ROW - 2, Ui.GOLD);
            Ui.sign(g, "head", x0 + 7, y + 2, Ui.GOLD);
            g.drawString(font, Ui.fit(font, v.name(), LIST_W - 40), x0 + 21, y + 3, Ui.GOLD, false);
            if (v.offer()) {
                // something new to take: a small mark that breathes
                int c = Ui.mix(Ui.GOLD_DARK, Ui.GOLD_LIGHT, Ui.pulse(1400));
                g.fill(x0 + LIST_W - 12, y + 2, x0 + LIST_W - 10, y + 8, c);
                g.fill(x0 + LIST_W - 12, y + 9, x0 + LIST_W - 10, y + 11, c);
            }
            spots.add(new Object[] {x0 + 3, Math.max(y, y0 + 3), x0 + LIST_W - 3, Math.min(y + HEAD_ROW - 2, y1 - 3), v.kind(), ""});
            y += HEAD_ROW;
            for (ClientVillage.Quest q : v.quests()) {
                boolean sel = q.id().equals(quest);
                boolean ov = inside && in(mouseX, mouseY, x0 + 3, y, x0 + LIST_W - 3, y + ROW - 1);
                if (sel || ov) g.blitSprite(Ui.sprite("tab_self"), x0 + 3, y, LIST_W - 6, ROW - 1);
                if (sel) g.fill(x0 + 3, y, x0 + 4, y + ROW - 1, Ui.GOLD);
                QuestTracker.mark(g, x0 + 12, y + 2, q.done());
                int colour = q.done() ? Ui.MUTED : q.ready() ? Ui.GOLD_LIGHT : Ui.TEXT;
                boolean followed = q.id().equals(view.followed());
                g.drawString(font, Ui.fit(font, q.title(), LIST_W - 36 - (followed ? 10 : 0)), x0 + 23, y + 2, colour, false);
                if (followed) Ui.sign(g, "goal", x0 + LIST_W - 16, y + 1, Ui.CYAN);
                spots.add(new Object[] {x0 + 3, Math.max(y, y0 + 3), x0 + LIST_W - 3, Math.min(y + ROW - 1, y1 - 3), v.kind(), q.id()});
                y += ROW;
            }
            y += 4;
        }
        g.disableScissor();
        listHeight = y + listScroll - y0 - 5;
    }

    // ---- the chosen quest ----

    private void page(GuiGraphics g, ClientVillage.View view, int x0, int y0, int x1, int y1, int mouseX, int mouseY) {
        ClientVillage.Villager v = null;
        for (ClientVillage.Villager c : view.villagers()) if (c.kind().equals(villager)) v = c;
        if (v == null) return;
        ClientVillage.Quest q = null;
        for (ClientVillage.Quest c : v.quests()) if (c.id().equals(quest)) q = c;
        int x = x0 + 9, right = x1 - 9, y = y0 + 8;
        if (q == null) {
            g.drawString(font, v.name(), x, y, Ui.GOLD, false);
            Ui.ornament(g, x, y + 12, right);
            y += 20;
            long running = v.quests().stream().filter(c -> !c.done()).count(), done = v.quests().size() - running;
            g.drawString(font, tr("village.journal.count", "%s laufend, %s abgeschlossen", running, done), x, y, Ui.TEXT, false);
            y += 12;
            String more = v.offer() ? tr("village.journal.offer", "Hat eine Aufgabe für dich.") : v.quests().isEmpty() ? tr("village.journal.nothing", "Hat gerade nichts für dich.") : "";
            if (!more.isEmpty()) g.drawString(font, more, x, y, v.offer() ? Ui.GOLD_LIGHT : Ui.MUTED, false);
            return;
        }
        boolean follows = q.id().equals(view.followed());
        int footH = q.done() ? 0 : 24;
        pageScroll = Math.max(0, Math.min(pageScroll, Math.max(0, pageHeight - (y1 - y0 - 10 - footH))));
        g.enableScissor(x0 + 2, y0 + 3, x1 - 2, y1 - 3 - footH);
        y -= pageScroll;
        String state = q.done() ? tr("village.journal.done", "fertig") : q.ready() ? tr("village.journal.ready", "bereit") : tr("village.journal.running", "läuft");
        int chipW = font.width(state) + 10;
        g.drawString(font, Ui.fit(font, q.title(), right - x - chipW - 6), x, y + 2, Ui.GOLD, false);
        Ui.chip(g, font, state, right - chipW, y, q.done() ? Ui.GREEN : q.ready() ? Ui.GOLD : Ui.CYAN);
        Ui.ornament(g, x, y + 15, right);
        y += 22;
        for (FormattedCharSequence line : font.split(Component.literal(q.text()), right - x)) {
            g.drawString(font, line, x, y, Ui.TEXT, false);
            y += 10;
        }
        y += 6;
        if (!q.tasks().isEmpty()) {
            g.drawString(font, tr("village.journal.tasks", "Aufgaben"), x, y, Ui.MUTED, false);
            y += 12;
            for (ClientVillage.Task t : q.tasks()) {
                String count = t.need() > 1 ? Ui.number(t.have()) + " / " + Ui.number(t.need()) : "";
                int cw = font.width(count);
                QuestTracker.mark(g, x + 1, y + 1, t.done());
                g.drawString(font, Ui.fit(font, t.label(), right - x - 12 - (cw > 0 ? cw + 6 : 0)), x + 12, y, t.done() ? Ui.MUTED : Ui.TEXT, false);
                if (cw > 0) g.drawString(font, count, right - cw, y, t.done() ? Ui.GREEN : Ui.TEXT, false);
                y += 10;
                if (t.need() > 1) {
                    Ui.bar(g, x + 12, y, right, 5, (int) (t.have() * 100 / t.need()), t.done() ? Ui.GREEN : Ui.GOLD, !t.done() && !q.done());
                    y += 8;
                }
                y += 2;
            }
            y += 4;
        }
        if (!q.rewards().isEmpty()) {
            g.drawString(font, q.done() ? tr("village.journal.rewarded", "Erhalten") : tr("village.journal.rewards", "Belohnung"), x, y, Ui.MUTED, false);
            y += 12;
            for (ClientVillage.Reward r : q.rewards()) {
                if (r.kind().equals("item") && !r.icon().isEmpty()) {
                    Ui.slotItem(g, r.icon(), x, y);
                    g.drawString(font, Ui.fit(font, r.label(), right - x - 24), x + 24, y + 5, Ui.TEXT, false);
                    y += 21;
                } else {
                    Ui.sign(g, r.kind().equals("unlock") ? "crown" : r.kind().equals("points") ? "goal" : "shield", x + 4, y + 1, r.kind().equals("unlock") ? Ui.GOLD_LIGHT : Ui.PURPLE);
                    g.drawString(font, Ui.fit(font, r.label(), right - x - 24), x + 24, y + 2, r.kind().equals("unlock") ? Ui.GOLD_LIGHT : Ui.TEXT, false);
                    y += 14;
                }
            }
        }
        g.disableScissor();
        pageHeight = y + pageScroll - y0 - 8;
        int seen = y1 - y0 - 10 - footH;
        if (pageHeight > seen) {
            // more below or above: a thin bar on the page's edge says so and where the page stands
            int top = y0 + 4, track = y1 - 4 - footH - top;
            int thumb = Math.max(8, track * seen / pageHeight);
            int at = top + (track - thumb) * pageScroll / Math.max(1, pageHeight - seen);
            g.fill(x1 - 5, top, x1 - 3, top + track, Ui.SHADOW);
            g.fill(x1 - 5, at, x1 - 3, at + thumb, Ui.GOLD);
        }

        if (!q.done()) {
            // the foot of the page: where to go, and the button that puts the quest on the screen's edge
            int by = y1 - 24;
            Ui.rule(g, x0 + 6, by - 2, x1 - 6);
            String label = follows ? tr("village.journal.unfollow", "Nicht mehr verfolgen") : tr("village.journal.follow", "Verfolgen");
            int bw = font.width(label) + 18;
            followX0 = right - bw;
            followY0 = by + 2;
            followX1 = right;
            followY1 = by + 20;
            canFollow = true;
            boolean over = in(mouseX, mouseY, followX0, followY0, followX1, followY1);
            g.blitSprite(Ui.sprite(follows ? over ? "button_hover" : "button" : over ? "button_primary_hover" : "button_primary"), followX0, followY0, bw, 18);
            g.drawString(font, label, followX0 + 9, followY0 + 5, follows ? over ? Ui.GOLD_LIGHT : Ui.TEXT : 0xFF2a1a0c, false);
            if (q.ready() && !q.auto()) g.drawString(font, Ui.fit(font, tr("village.tracker.back", "Zurück zu: %s", v.name()), followX0 - x - 8), x, by + 7, Ui.GOLD_LIGHT, false);
        }
    }

    // ---- points, lasting effects, unlocks ----

    private void foot(GuiGraphics g, ClientVillage.View view, int x0, int y, int x1, int mouseX, int mouseY) {
        int x = x0;
        for (ClientVillage.Points p : view.points()) {
            if (x > x1 - 120) break;
            x += Ui.chip(g, font, p.name() + "  " + Ui.number(p.value()), x, y, Ui.PURPLE) + 5;
        }
        int rx = x1;
        if (!view.unlocks().isEmpty()) {
            String label = tr("village.journal.unlocks", "Freigeschaltet") + "  " + view.unlocks().size();
            int cw = font.width(label) + 10;
            rx -= cw;
            Ui.chip(g, font, label, rx, y, Ui.GOLD);
            if (in(mouseX, mouseY, rx, y, rx + cw, y + 12)) hover(view.unlocks().toArray(String[]::new));
            rx -= 5;
        }
        if (!view.buffs().isEmpty()) {
            String label = tr("village.journal.buffs", "Dauerhaft") + "  " + view.buffs().size();
            int cw = font.width(label) + 10;
            rx -= cw;
            Ui.chip(g, font, label, rx, y, Ui.GREEN);
            if (in(mouseX, mouseY, rx, y, rx + cw, y + 12)) hover(view.buffs());
        }
        if (view.points().isEmpty() && view.unlocks().isEmpty() && view.buffs().isEmpty()) {
            String key = ClientVillage.JOURNAL.getTranslatedKeyMessage().getString();
            g.drawString(font, tr("village.journal.key", "Das Tagebuch öffnest du mit [%s].", key), x0 + 2, y + 2, Ui.DIM, false);
        }
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            if (canFollow && in((int) mx, (int) my, followX0, followY0, followX1, followY1)) {
                boolean follows = quest.equals(ClientVillage.view().followed());
                PacketDistributor.sendToServer(new VillageNet.Act(0, VillageNet.Act.FOLLOW, 0, follows ? "" : quest));
                minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1f));
                return true;
            }
            for (Object[] s : spots) {
                if (in((int) mx, (int) my, (int) s[0], (int) s[1], (int) s[2], (int) s[3])) {
                    villager = (String) s[4];
                    quest = (String) s[5];
                    picked = true;
                    pageScroll = 0;
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (mx < left + 10 + LIST_W + 3) listScroll -= (int) (dy * 12);
        else pageScroll -= (int) (dy * 12);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (ClientVillage.JOURNAL.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
