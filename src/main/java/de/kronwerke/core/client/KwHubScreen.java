package de.kronwerke.core.client;

import de.kronwerke.core.client.ui.FlatButton;
import de.kronwerke.core.client.ui.Heads;
import de.kronwerke.core.client.ui.KwScreen;
import de.kronwerke.core.client.ui.Ui;
import de.kronwerke.core.client.ui.Works;
import de.kronwerke.core.config.KronwerkeClientConfig;
import de.kronwerke.core.net.KwNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static de.kronwerke.core.client.ui.Works.*;

/**
 * The /kw menu as a switch cabinet of the works ("Schaltwerk", tools/ui/worksview.py is its
 * drawing). The header carries the name plate and one lever per page: the open page's lever is
 * pulled and its sign lit. Pulling another lever runs it down its slot, a roller shutter drops
 * over the board and rises over the new page. The pages are instruments: the five stages as
 * gauges on one pipe (the done ones full, the running one turning its cog, letting off steam and
 * trembling, the locked ones frozen over) with the delivery note of the chosen stage pinned under
 * them; the ranking as a rack of punch cards beside the player's own card; the options as a
 * switch board of enamel modules; the help as an operating manual and command tickets that put
 * their command into the chat. On the bottom rail the ways out: the quest book, the map,
 * Discord, the website, the whitelist for streamers, the admin panel for the team.
 *
 * <p>On a small window the cabinet keeps its parts and gives up room: the name plate keeps its
 * crown, the signs their lamps, the gauges shrink, the note scrolls, the ways out keep their signs.
 */
public final class KwHubScreen extends KwScreen {
    private static final String DISCORD = "https://discord.gg/DZs3XyyHDj";
    private static final String WEBSITE = "https://kronwerke.com";
    /** The cabinet's size where the window has room for it, as drawn. */
    private static final int CAB_W = 456, CAB_H = 292;
    private static final int[] CLOUDS = {192, 256, 320, 448, 608};
    private static final String[][] PAGES = {{"tab_goals", "Ziele"}, {"tab_ranks", "Rangliste"}, {"tab_options", "Optionen"}, {"tab_help", "Hilfe"}};
    private static final String[] WORKS_DE = {"Steinwerk", "Messingwerk", "Stahlwerk", "Sternwerk", "Chaoswerk"};
    private static final String[] WORKS_SHORT_DE = {"Stein", "Messing", "Stahl", "Stern", "Chaos"};
    /** The lever's run, the shutter's fall and its rise: four pictures each, at ten a second. */
    private static final int PULL = 4, FALL = 8, DONE = 12;
    /** How long the answer of the last action stays pinned to the board, in milliseconds. */
    private static final int MESSAGE_MS = 6000;
    /** The page that was open last, kept while the game runs. */
    private static int page;

    /** A place on the cabinet that answers a click this picture. */
    private record Hit(int x0, int y0, int x1, int y1, Runnable run) {
    }

    private enum State { DONE, RUNNING, HELD, LOCKED }

    private KwNetwork.HubPayload data;
    /** The stage the delivery note shows; chosen by hand once the player clicked a gauge. */
    private int selected = -1;
    private boolean chosen;
    /** The page a pulled lever opens, the page it leaves, and when it was pulled (on the cabinet's clock). */
    private int target = -1, from;
    private long pulledAt;
    private boolean swapped;
    private long messageAt;
    private int noteScroll, noteMax, rackScroll, rackMax, manualScroll, manualMax, ticketScroll, ticketMax;
    private boolean sliding;
    private int clickX;
    private final List<Hit> hits = new ArrayList<>();
    private final List<AbstractWidget> pageWidgets = new ArrayList<>();
    private int ix0, iy0, ix1, iy1, cy0, cy1;

    private KwHubScreen(KwNetwork.HubPayload data) {
        super(Component.literal("Kronwerke"));
        this.data = data;
        if (!data.message().getString().isEmpty()) messageAt = Works.millis();
    }

    public static void receive(KwNetwork.HubPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof KwHubScreen s) {
            s.data = payload;
            if (!payload.message().getString().isEmpty()) s.messageAt = Works.millis();
            if (s.selected >= payload.goals().size() || !s.chosen) s.selected = -1;
            s.rebuildWidgets();
        } else {
            mc.setScreen(new KwHubScreen(payload));
        }
    }

    @Override
    protected int panelWidth() {
        return CAB_W;
    }

    @Override
    protected int panelHeight() {
        return CAB_H;
    }

    private boolean small() {
        return h < CAB_H;
    }

    private boolean narrow() {
        return w < CAB_W;
    }

    // ---- data --------------------------------------------------------------------------------

    private KwNetwork.GoalView running() {
        for (KwNetwork.GoalView gv : data.goals()) if (gv.more().active()) return gv;
        return null;
    }

    private static State state(KwNetwork.GoalView gv) {
        if (gv.more().active()) return gv.state().equals("wartet auf das Event") ? State.HELD : State.RUNNING;
        return gv.percent() >= 100 ? State.DONE : State.LOCKED;
    }

    /** The stage the note shows when the player has not chosen one: the running one, else the next to come, else the last. */
    private int defaultStage() {
        List<KwNetwork.GoalView> goals = data.goals();
        for (int i = 0; i < goals.size(); i++) if (goals.get(i).more().active()) return i;
        for (int i = 0; i < goals.size(); i++) if (goals.get(i).more().estimate()) return i;
        return goals.size() - 1;
    }

    /** The goal's title in the player's language: the pack's lang files, the server's title as fallback. */
    private static String title(KwNetwork.GoalView gv) {
        return tr("goal." + gv.more().id() + ".title", gv.title());
    }

    /** The works a stage builds (Steinwerk, Messingwerk ...), for its gauge. */
    private static String worksName(int i, KwNetwork.GoalView gv) {
        String fallback = i < WORKS_DE.length ? WORKS_DE[i] : tr("hub.stage", "Stufe %s", i + 1);
        return tr("hub.works." + gv.more().id(), fallback);
    }

    /** What a gauge says under its name: done, how far it runs, waiting for its event, locked. */
    private static String stateLabel(KwNetwork.GoalView gv, boolean small) {
        return switch (state(gv)) {
            case DONE -> tr("goal.state.done", "geschafft");
            case RUNNING -> small ? gv.percent() + " %" : tr("hub.state_running", "läuft, %s %%", gv.percent());
            case HELD -> tr("hub.state_held", "wartet");
            default -> tr("goal.state.locked", "gesperrt");
        };
    }

    /** The works' short name (Messing for Messingwerk), for gauges that stand close together. */
    private static String worksShort(int i, KwNetwork.GoalView gv) {
        String fallback = i < WORKS_SHORT_DE.length ? WORKS_SHORT_DE[i] : Integer.toString(i + 1);
        return tr("hub.works_short." + gv.more().id(), fallback);
    }

    private static String pillarName(KwNetwork.GoalView gv, String id) {
        for (String p : gv.more().pillars()) {
            int bar = p.indexOf('|');
            if (bar > 0 && p.substring(0, bar).equals(id)) return tr("goal." + gv.more().id() + ".pillar." + id, p.substring(bar + 1));
        }
        return id;
    }

    /** Item names come from the client, so they are in the player's language. */
    private static String itemName(KwNetwork.ItemView it) {
        String n = de.kronwerke.core.Text.item(it.id()).getString();
        return n.isEmpty() || n.equals(it.id()) ? it.name() : n;
    }

    private static long parse(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private String pageName(int k) {
        return tr("hub." + PAGES[k][0], PAGES[k][1]);
    }

    private void send(String action) {
        PacketDistributor.sendToServer(new KwNetwork.ActionPayload(action, ""));
    }

    private static void sound(boolean lever, float pitch) {
        var sm = Minecraft.getInstance().getSoundManager();
        if (lever) sm.play(SimpleSoundInstance.forUI(SoundEvents.LEVER_CLICK, pitch, 0.35f));
        else sm.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
    }

    // ---- the lever and the shutter -------------------------------------------------------------

    /** Pictures since the lever was pulled, on the cabinet's clock. */
    private long since() {
        return Works.frame() - pulledAt;
    }

    private void pull(int k) {
        int now = target >= 0 ? target : page;
        if (k == now) return;
        if (target >= 0) {
            // a second lever while the first still runs: the first one's page is simply there
            page = target;
            target = -1;
        }
        from = page;
        target = k;
        swapped = false;
        pulledAt = Works.frame();
        sound(true, 1.0f);
    }

    /** How far each lever is pulled, 0 to 4. */
    private int leverStep(int k) {
        if (target < 0) return k == page ? 4 : 0;
        int p = (int) Math.min(4, since() + 1);
        if (k == target) return p;
        if (k == from) return 4 - p;
        return 0;
    }

    /** How far the shutter is down: it falls over the old page and rises over the new one. */
    private double shutter() {
        if (target < 0) return 0;
        long f = since();
        if (f < PULL) return 0;
        if (f < FALL) return (f - PULL + 1) / 4.0;
        if (f < DONE) return 1 - (f - FALL + 1) / 4.0;
        return 0;
    }

    private int shutterFoot() {
        return cy0 + (int) Math.round((cy1 - cy0) * shutter());
    }

    @Override
    protected void beforeRender() {
        if (target >= 0) {
            long f = since();
            if (f >= FALL && !swapped) {
                // the board is covered: the new page goes in behind the shutter
                swapped = true;
                page = target;
                rebuildWidgets();
            }
            if (f >= DONE) target = -1;
        }
        int foot = shutterFoot();
        for (AbstractWidget wd : pageWidgets) wd.visible = wd.getY() >= foot;
    }

    // ---- layout -------------------------------------------------------------------------------

    @Override
    protected void init() {
        super.init();
        ix0 = left + FRAME;
        iy0 = top + FRAME;
        ix1 = left + w - FRAME;
        iy1 = top + h - FRAME;
        cy0 = iy0 + BEAM;
        cy1 = iy1 - RAIL;
        if (selected < 0) selected = defaultStage();
        pageWidgets.clear();
        initRail();
        if (page == 2) initOptionButtons();
    }

    /** The ways out on the rail: the player's on the left, the team's on the right; their signs alone where the names do not fit. */
    private void initRail() {
        int y = cy1 + 5;
        String[] names = {tr("hub.quests", "Questbuch"), tr("hub.map", "Karte"), "Discord", "Website"};
        String[] signs = {"book", "map", "chat", "globe"};
        String[] tips = {tr("hub.quests_tip", "Öffnet das Questbuch"), tr("hub.map_tip", "Öffnet die große Karte"),
                tr("hub.discord_tip", "Der Discord von Kronwerke"), tr("hub.website_tip", "Status, Stufen und Chronik")};
        Runnable[] runs = {this::openQuests, this::openMap, () -> ConfirmLinkScreen.confirmLinkNow(this, DISCORD, true), () -> ConfirmLinkScreen.confirmLinkNow(this, WEBSITE, true)};
        List<String> tNames = new ArrayList<>(), tSigns = new ArrayList<>(), tTips = new ArrayList<>();
        List<Runnable> tRuns = new ArrayList<>();
        if (data.streamer()) {
            tNames.add("Whitelist");
            tSigns.add("head");
            tTips.add(tr("hub.whitelist_tip", "Deine Plätze und wer drin ist"));
            tRuns.add(() -> send("menu"));
        }
        if (data.admin()) {
            tNames.add("Admin");
            tSigns.add("shield");
            tTips.add(tr("hub.admin_tip", "Season, Ziele, Team, Obelisk"));
            tRuns.add(() -> send("admin"));
        }
        // the plates as wide as drawn; where the two groups would touch, narrower; then their signs alone
        int pad = 0;
        for (int p : new int[]{30, 22}) {
            int need = 0;
            for (String n : names) need += font.width(n) + p + 4;
            for (String n : tNames) need += font.width(n) + p + 4;
            if (need - 8 + 6 <= ix1 - ix0 - 12) {
                pad = p;
                break;
            }
        }
        boolean signsOnly = pad == 0;
        int x = ix0 + 6;
        for (int i = 0; i < names.length; i++) {
            int bw = signsOnly ? 22 : font.width(names[i]) + pad;
            FlatButton b = FlatButton.of(x, y, bw, signsOnly ? "" : names[i], runs[i]).sign(signs[i]);
            addRenderableWidget(signsOnly ? b.tip(names[i], tips[i]) : b.tip(tips[i]));
            x += bw + 4;
        }
        x = ix1 - 6;
        for (int i = tNames.size() - 1; i >= 0; i--) {
            int bw = signsOnly ? 22 : font.width(tNames.get(i)) + pad;
            x -= bw;
            FlatButton b = FlatButton.of(x, y, bw, signsOnly ? "" : tNames.get(i), tRuns.get(i)).sign(tSigns.get(i));
            addRenderableWidget(signsOnly ? b.tip(tNames.get(i), tTips.get(i)) : b.tip(tTips.get(i)));
            x -= 4;
        }
    }

    private void initOptionButtons() {
        int gap = 8;
        int by = cy1 - (small() ? 24 : 26);
        String opt = tr("hub.opt_game", "Spieloptionen"), keys = tr("hub.opt_keys", "Tastenbelegung");
        int w1 = font.width(opt) + 32, w2 = font.width(keys) + 32;
        if (w1 + w2 + 4 > ix1 - ix0 - 2 * gap) {
            w1 = w2 = (ix1 - ix0 - 2 * gap - 4) / 2;
        }
        FlatButton a = FlatButton.of(ix0 + gap, by, w1, opt, () -> minecraft.setScreen(new net.minecraft.client.gui.screens.options.OptionsScreen(this, minecraft.options)))
                .sign("cog").tip(tr("hub.opt_game_tip", "Grafik, Ton, Steuerung: die Optionen des Spiels"));
        FlatButton b = FlatButton.of(ix0 + gap + 4 + w1, by, w2, keys, () -> minecraft.setScreen(new net.minecraft.client.gui.screens.options.controls.KeyBindsScreen(this, minecraft.options)))
                .sign("key").tip(tr("hub.opt_keys_tip", "Alle Tasten des Packs zum Nachsehen und Ändern"));
        pageWidgets.add(addRenderableWidget(a));
        pageWidgets.add(addRenderableWidget(b));
    }

    private void openQuests() {
        onClose();
        if (minecraft.player != null) minecraft.player.connection.sendCommand("ftbquests open_book");
    }

    /** The large map of FTB Chunks: its own screen where the mod is there, else its key. */
    private void openMap() {
        onClose();
        try {
            Class.forName("dev.ftb.mods.ftbchunks.client.gui.LargeMapScreen").getMethod("openMap").invoke(null);
            return;
        } catch (ReflectiveOperationException | LinkageError e) {
            // another version of the mod: its key does the same
        }
        for (KeyMapping km : minecraft.options.keyMappings) {
            if (km.getName().equals("key.ftbchunks.map") && !km.isUnbound()) KeyMapping.click(km.getKey());
        }
    }

    // ---- input --------------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (button != 0) return false;
        clickX = (int) mx;
        // what the shutter covers cannot be reached
        boolean covered = my >= cy0 && my < shutterFoot();
        for (Hit hit : new ArrayList<>(hits)) {
            if (!(covered && hit.y0 >= cy0) && in((int) mx, (int) my, hit.x0, hit.y0, hit.x1, hit.y1)) {
                hit.run.run();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (sliding && page == 2) {
            cloudsAt((int) mx);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        sliding = false;
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int d = (int) (-sy * 21);
        switch (page) {
            case 0 -> noteScroll = clamp(noteScroll + d, noteMax);
            case 1 -> rackScroll = clamp(rackScroll + d, rackMax);
            case 3 -> {
                if (mx < helpSplit()) manualScroll = clamp(manualScroll + d, manualMax);
                else ticketScroll = clamp(ticketScroll + d, ticketMax);
            }
            default -> {
            }
        }
        return true;
    }

    private static int clamp(int v, int max) {
        return Math.max(0, Math.min(max, v));
    }

    // ---- drawing --------------------------------------------------------------------------------

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        hits.clear();
        super.renderBackground(g, mouseX, mouseY, partial);
    }

    @Override
    protected void drawHeader(GuiGraphics g, int mouseX, int mouseY) {
        // the levers as they fit: the name plate with its name and the signs with lamps, then less
        int[][] modes = {{1, 1, 7}, {0, 1, 7}, {0, 0, 4}, {-1, 0, 3}};
        int plate = 0, lamps = 0, gap = 4;
        for (int[] m : modes) {
            plate = m[0];
            lamps = m[1];
            gap = m[2];
            // the last sign may come up to a pixel before the stop button, as drawn
            if (leversEnd(plate, lamps, gap) <= ix1 - 22) break;
        }
        int x;
        if (plate >= 0) {
            Works.nameplate(g, font, ix0 + 5, iy0 + 5, plate == 1);
            x = ix0 + 5 + Works.nameplateWidth(font, plate == 1) + (plate == 1 ? 9 : 4);
        } else {
            x = ix0 + 5;
        }
        boolean moving = target >= 0;
        for (int k = 0; k < PAGES.length; k++) {
            String name = pageName(k);
            int step = leverStep(k);
            Works.lever(g, x, iy0 + 2, step);
            int lx = x + 15;
            int lw = font.width(name) + 9 + (lamps == 1 ? 12 : 0);
            boolean lit = step >= 3;
            boolean over = !moving && !lit && in(mouseX, mouseY, x, iy0 + 2, lx + lw, iy0 + 30);
            Works.enamel(g, lx, iy0 + 9, lw, 14, lit);
            if (lamps == 1) Works.lamp(g, lit ? "amber" : "off", lx + 3, iy0 + 11);
            Works.ink(g, font, name, lx + 3 + (lamps == 1 ? 12 : 0), iy0 + 12, lit || over ? INK : INK2);
            int page = k;
            hits.add(new Hit(x, iy0 + 2, lx + lw, iy0 + 30, () -> pull(page)));
            x = lx + lw + gap;
        }
        stopButton(g, ix1 - 21, iy0 + 7, mouseX, mouseY);
    }

    private int leversEnd(int plate, int lamps, int gap) {
        int x = plate >= 0 ? ix0 + 5 + Works.nameplateWidth(font, plate == 1) + (plate == 1 ? 9 : 4) : ix0 + 5;
        for (int k = 0; k < PAGES.length; k++) x += 15 + font.width(pageName(k)) + 9 + (lamps == 1 ? 12 : 0) + (k < PAGES.length - 1 ? gap : 0);
        return x;
    }

    @Override
    protected void drawContent(GuiGraphics g, int mouseX, int mouseY, float partial) {
        Works.rail(g, ix0, cy1, ix1, RAIL);
        // the content goes only where the shutter has not come down
        int foot = shutterFoot();
        boolean covered = foot > cy0;
        int mx = covered && mouseY < foot ? -1000 : mouseX, my = covered && mouseY < foot ? -1000 : mouseY;
        if (covered) scissor(g, ix0, foot, ix1, cy1);
        switch (page) {
            case 1 -> drawRanks(g, mx, my);
            case 2 -> drawOptions(g, mx, my);
            case 3 -> drawHelp(g, mx, my);
            default -> drawGoals(g, mx, my);
        }
        if (covered) g.disableScissor();
    }

    @Override
    protected void drawOver(GuiGraphics g, int mouseX, int mouseY, float partial) {
        double s = shutter();
        if (s > 0) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 300);
            Works.shutter(g, ix0, cy0, ix1, cy1, s);
            g.pose().popPose();
        }
        drawMessage(g, mouseX, mouseY);
    }

    private boolean messageShown() {
        return !data.message().getString().isEmpty() && messageAt != 0 && Works.millis() - messageAt <= MESSAGE_MS;
    }

    /** The answer to the last action, a slip pinned to the board's foot for a few seconds; a click takes it off. */
    private void drawMessage(GuiGraphics g, int mouseX, int mouseY) {
        String msg = data.message().getString();
        if (!messageShown()) return;
        String shown = Ui.fit(font, msg, ix1 - ix0 - 40);
        int mw = font.width(shown) + 18, mh = 14;
        int x = ix1 - 8 - mw, y = cy1 - 6 - mh;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        Works.ticket(g, x, y, mw, mh, false);
        Works.ink(g, font, shown, x + 10, y + 3, data.error() ? INK_RED : INK_GREEN);
        g.pose().popPose();
        hits.add(0, new Hit(x, y, x + mw, y + mh, () -> messageAt = 0));
    }

    // ---- goals: the gauges on their pipe, the delivery note ---------------------------------------

    private void drawGoals(GuiGraphics g, int mouseX, int mouseY) {
        List<KwNetwork.GoalView> goals = data.goals();
        int n = goals.size();
        if (n == 0) {
            Works.onWood(g, font, tr("hub.no_goals", "Keine Ziele geladen."), ix0 + 10, cy0 + 10, ON_WOOD_SOFT);
            return;
        }
        boolean small = small();
        double span = (ix1 - ix0 - 20) / (double) n;
        int gy = cy0 + (small ? 22 : 26);
        int r = small ? 11 : 13;
        int hy = gy - 4;
        long t = Works.frame();
        boolean steam = shutter() == 0;
        // the gauges carry their full names where every one of them fits, else all the short ones
        int room = small ? (int) span - 2 : (int) span - 16;
        boolean shortNames = false;
        for (int i = 0; i < n; i++) shortNames |= font.width(worksName(i, goals.get(i))) > room;
        // and their states keep their lamps where lamp and word fit under every one of them
        boolean lampFits = true;
        for (KwNetwork.GoalView gv : goals) lampFits &= font.width(stateLabel(gv, small)) + 12 <= (int) span - 4;
        // the pipe that joins the gauges
        int px0 = ix0 + 4, px1 = ix1 - 4;
        g.fill(px0, gy - 2, px1, gy + 3, DARK);
        g.fill(px0, gy - 1, px1, gy + 2, BRASS[3]);
        g.fill(px0, gy - 1, px1, gy, BRASS[1]);
        g.fill(px0, gy + 1, px1, gy + 2, BRASS[4]);
        for (int i = 0; i < n; i++) {
            KwNetwork.GoalView gv = goals.get(i);
            State st = state(gv);
            boolean frozen = st == State.LOCKED, live = st == State.RUNNING || st == State.HELD;
            int cx = (int) (ix0 + 10 + span * (i + 0.5));
            if (frozen) {
                // the pipe is iced over where the works have not reached yet
                int seg0 = (int) (cx - span / 2), seg1 = (int) (cx + span / 2);
                g.fill(seg0, gy - 1, seg1, gy + 2, Works.mix(BRASS[3], ICE[2], 0.6));
                g.fill(seg0, gy - 1, seg1, gy, ICE[1]);
                int iw = Math.min(ICICLES_W, seg1 - seg0 - 6);
                int u = (i * 53) % Math.max(1, ICICLES_W - iw);
                if (iw > 0) Works.blit(g, ICICLES, ICICLES_W, 10, u, 0, seg0 + 3, gy + 3, iw, 10);
            }
            // the flange the gauge sits on
            g.fill(cx - 6, gy - 4, cx + 7, gy + 5, DARK);
            g.fill(cx - 5, gy - 3, cx + 6, gy + 4, frozen ? IRON[3] : BRASS[4]);
            if (live) {
                int hr = r + 8;
                Works.blit(g, Works.sprite(small ? "glow_small" : "glow"), cx - hr, hy - hr, 2 * hr + 1, 2 * hr + 1);
            }
            int s = 2 * r + 3;
            Works.blit(g, Works.sprite((small ? "gauge_small" : "gauge") + (frozen ? "_frozen" : "")), cx - s / 2, hy - s / 2, s, s);
            double frac = st == State.DONE ? 1 : live ? gv.percent() / 100.0 + (st == State.RUNNING ? 0.012 * Math.sin(t * 1.7) : 0) : 0;
            Works.needle(g, cx, hy, r, frac, frozen ? IRON[3] : REDS[1]);
            if (frozen) Works.blit(g, Works.sprite("snow_cap_" + i % 5), cx - 9, hy - r - 4, 18, 4);
            if (live) {
                // the running works turn their cog and let off steam; held, they stand and wait
                Works.blit(g, Works.sprite("cog_" + (st == State.RUNNING ? t % 8 : 0)), cx + 9, hy - r - 4, 19, 19);
                if (steam && st == State.RUNNING) {
                    // the steam rises behind the header's beam, which stands in front of the board
                    scissor(g, ix0, cy0, ix1, cy1);
                    for (int k = 0; k < 2; k++) {
                        int j = (int) ((t + 6 * k) % 12);
                        double age = j / 12.0;
                        Works.blit(g, Works.sprite("steam_" + k + "_" + j), cx - 16 - (int) (age * 3), hy - r - 15 - (int) (age * 5), 18, 18);
                    }
                    g.disableScissor();
                }
                g.fill(cx - 9, hy - r - 1, cx - 5, hy - r + 3, BRASS[4]);
                g.fill(cx - 10, hy - r - 2, cx - 4, hy - r, BRASS[2]);
            }
            // its name and its state
            String nm = shortNames ? worksShort(i, gv) : worksName(i, gv);
            int py = gy + r + 2;
            boolean picked = i == selected && chosen && i != defaultStage();
            if (!small) {
                int pw = (int) span - 8;
                Works.enamel(g, cx - pw / 2, py, pw, 14, picked);
                String fit = Ui.fit(font, nm, room);
                Works.ink(g, font, fit, cx - font.width(fit) / 2, py + 3, frozen ? INK_FADE : INK);
            } else {
                String fit = Ui.fit(font, nm, room);
                Works.onWood(g, font, fit, cx - font.width(fit) / 2, py + 3, picked ? GLOW[2] : frozen ? ICE[3] : ENAMEL[0]);
            }
            String lab = stateLabel(gv, small);
            int col = st == State.DONE ? Works.DONE : live ? GLOW[1] : LOCKED;
            int lw = font.width(lab) + (lampFits ? 12 : 0), lx = cx - lw / 2, ly = py + (small ? 14 : 16);
            if (lampFits) Works.lamp(g, st == State.DONE ? "green" : live ? "amber" : "off", lx, ly);
            Works.onWood(g, font, lab, lx + (lampFits ? 12 : 0), ly + 1, col);
            int hx0 = (int) (cx - span / 2), hx1 = (int) (cx + span / 2);
            int stage = i;
            hits.add(new Hit(hx0, hy - r - 6, hx1, ly + 10, () -> {
                if (selected != stage || !chosen) sound(false, 1.2f);
                selected = stage;
                chosen = true;
                noteScroll = 0;
            }));
            if (in(mouseX, mouseY, hx0, hy - r - 6, hx1, ly + 10)) {
                hover(List.of(Component.literal(nm).withStyle(ChatFormatting.GOLD), Component.literal(title(gv)),
                        Component.literal(st == State.DONE ? tr("hub.ring_done", "Geschafft") : live ? tr("hub.ring_running", "%s %% der Punkte sind im Obelisken", gv.percent())
                                : tr("hub.ring_locked", "Noch gesperrt")).withStyle(ChatFormatting.GRAY),
                        Component.literal(tr("hub.gauge_tip", "Klick: sein Lieferschein")).withStyle(ChatFormatting.DARK_GRAY)));
            }
        }
        // the delivery note pinned under the gauges
        int ny0 = gy + r + (small ? 30 : 34);
        int nx0 = ix0 + 8, nx1 = ix1 - 8, ny1 = cy1 - (small ? 4 : 6);
        Works.sheet(g, nx0, ny0, nx1, ny1);
        int sel = selected >= 0 && selected < n ? selected : defaultStage();
        note(g, goals.get(sel), sel, nx0, ny0, nx1, ny1, mouseX, mouseY);
    }

    /** A pillar of the note: its name and its items. */
    private record Pillar(String name, List<KwNetwork.ItemView> items) {
        int height() {
            return 12 + items.size() * 21;
        }
    }

    /** The delivery note's writing: the stage, what it needs by pillar, the player's own part. */
    private void note(GuiGraphics g, KwNetwork.GoalView gv, int index, int nx0, int ny0, int nx1, int ny1, int mouseX, int mouseY) {
        State st = state(gv);
        boolean small = small();
        int x = nx0 + 14, right = nx1 - 14;
        int y = ny0 + 7;
        String stage = tr("hub.stage_title", "Stufe %s: %s", index + 1, title(gv));
        String head = small ? stage : tr("hub.note", "Lieferschein") + "  " + stage;
        g.drawString(font, Works.bold(Works.fitBold(font, head, right - x)), x, y, INK_RED, false);
        String desc = gv.description().isEmpty() ? "" : tr("goal." + gv.more().id() + ".description", gv.description());
        if (desc.isEmpty()) {
            desc = switch (st) {
                case DONE -> tr("hub.desc_done", "Diese Stufe ist geschafft, die Welt ist ein Stück weiter.");
                case LOCKED -> tr("hub.desc_locked", "Öffnet sich, sobald die Stufe davor geschafft ist.");
                default -> tr("hub.desc_running", "Alles unten zählt. Abgegeben wird am Obelisken am Spawn.");
            };
        }
        if (!gv.more().event().isEmpty()) desc = tr("hub.event", "Das Event %s.", gv.more().event()) + " " + desc;
        boolean mineLine = st == State.RUNNING || st == State.HELD;
        // the items in two columns: the pillars in their order, split where the columns come out most even
        List<Pillar> pillars = pillars(gv);
        int split = pillars.size();
        // two columns while an item's name still has room beside its count; on a narrow note one
        if (pillars.size() > 1 && (right - x - 14) / 2 >= 140) {
            int best = Integer.MAX_VALUE;
            for (int k = 1; k < pillars.size(); k++) {
                int a = 0, b = 0;
                for (int i = 0; i < pillars.size(); i++) {
                    if (i < k) a += pillars.get(i).height();
                    else b += pillars.get(i).height();
                }
                if (Math.max(a, b) < best) {
                    best = Math.max(a, b);
                    split = k;
                }
            }
        }
        int bodyH = bodyHeight(gv, st, pillars, split);
        int bottom = ny1 - (mineLine && !small ? 18 : 6);
        // the description goes first when the note runs short, then the body scrolls
        boolean withDesc = !small && ny0 + 31 + bodyH <= bottom;
        int top = withDesc ? ny0 + 31 : ny0 + 20;
        if (withDesc) {
            Works.ink(g, font, Ui.fit(font, desc, right - x), x, ny0 + 18, INK2);
            if (font.width(desc) > right - x && in(mouseX, mouseY, x, ny0 + 17, right, ny0 + 27)) hover(lines(desc, 240));
        } else if (in(mouseX, mouseY, x, y - 1, right, y + 9)) {
            List<Component> tip = new ArrayList<>();
            tip.add(Component.literal(title(gv)).withStyle(ChatFormatting.GOLD));
            tip.addAll(lines(desc, 240));
            hover(tip);
        }
        int extra = small && mineLine ? 14 : 0;
        noteMax = Math.max(0, top + bodyH + extra - bottom);
        noteScroll = clamp(noteScroll, noteMax);
        boolean scrolls = noteMax > 0;
        if (scrolls) scissor(g, nx0 + 2, top - 2, nx1 - 4, bottom);
        int by = top - noteScroll;
        body(g, gv, st, pillars, split, x, by, right, top - 2, bottom, mouseX, mouseY);
        if (small && mineLine) mine(g, right, by + bodyH + 2);
        if (scrolls) {
            g.disableScissor();
            int sx = nx1 - 8;
            for (int yy = top; yy < bottom; yy += 2) Works.px(g, sx, yy, PAPER[4]);
            int th = Math.max(8, (bottom - top) * (bottom - top) / (bottom - top + noteMax));
            int ty = top + (bottom - top - th) * noteScroll / noteMax;
            g.fill(sx - 1, ty, sx + 2, ty + th, INK2);
        }
        if (mineLine && !small) mine(g, right, ny1 - 14);
    }

    /** A long text as tooltip lines of at most width pixels. */
    private List<Component> lines(String text, int width) {
        List<Component> out = new ArrayList<>();
        for (var part : font.getSplitter().splitLines(text, width, net.minecraft.network.chat.Style.EMPTY)) out.add(Component.literal(part.getString()));
        return out;
    }

    private List<Pillar> pillars(KwNetwork.GoalView gv) {
        List<Pillar> out = new ArrayList<>();
        List<String> order = new ArrayList<>();
        for (KwNetwork.ItemView it : gv.items()) if (!order.contains(it.pillar())) order.add(it.pillar());
        for (String id : order) {
            List<KwNetwork.ItemView> items = new ArrayList<>();
            for (KwNetwork.ItemView it : gv.items()) if (it.pillar().equals(id)) items.add(it);
            out.add(new Pillar(pillarName(gv, id), items));
        }
        return out;
    }

    private int bodyHeight(KwNetwork.GoalView gv, State st, List<Pillar> pillars, int split) {
        if (st == State.DONE) return 12 + Math.min(3, gv.more().top().size()) * 12;
        if (gv.items().isEmpty()) return 22;
        int a = 0, b = 0;
        for (int i = 0; i < pillars.size(); i++) {
            if (i < split) a += pillars.get(i).height();
            else b += pillars.get(i).height();
        }
        boolean lead = gv.more().estimate() || st == State.HELD;
        return Math.max(a, b) + (lead ? 12 : 0);
    }

    /** What the stage needs (or, done, who gave most), from y down; clipTop and clipBottom bound what is under the mouse. */
    private void body(GuiGraphics g, KwNetwork.GoalView gv, State st, List<Pillar> pillars, int split, int x, int y, int right,
                      int clipTop, int clipBottom, int mouseX, int mouseY) {
        boolean inside = mouseY >= clipTop && mouseY < clipBottom;
        if (st == State.DONE) {
            Works.ink(g, font, tr("hub.done_top", "Geschafft. Die fleißigsten Hände:"), x, y, INK_GREEN);
            List<String> top = gv.more().top();
            if (top.isEmpty()) {
                Works.ink(g, font, Ui.fit(font, tr("hub.no_names", "Ohne Namen, aber nicht ohne Hände."), right - x), x, y + 12, INK2);
                return;
            }
            int colw = (right - x - 14) / 2;
            for (int i = 0; i < top.size() && i < 6; i++) {
                String t = top.get(i);
                int bar = t.lastIndexOf('|');
                String who = bar < 0 ? t : t.substring(0, bar);
                String pts = bar < 0 ? "" : Ui.number(parse(t.substring(bar + 1)));
                int cx0 = x + (i / 3) * (colw + 14), ry = y + 12 + (i % 3) * 12;
                String rank = Integer.toString(i + 1);
                Works.ink(g, font, rank, cx0 + 6 - font.width(rank), ry, i < 3 ? INK_RED : INK2);
                Heads.face(g, who, cx0 + 10, ry, 8, PAPER[3]);
                Works.ink(g, font, Ui.fit(font, who, colw - 30 - font.width(pts)), cx0 + 22, ry, INK);
                Works.ink(g, font, pts, cx0 + colw - font.width(pts), ry, INK2);
            }
            return;
        }
        if (gv.items().isEmpty()) {
            int yy = y;
            for (var line : font.split(Component.literal(tr("hub.locked_list", "Noch gesperrt. Was sie braucht, steht hier, sobald die Stufe davor läuft.")), right - x)) {
                g.drawString(font, line, x, yy, INK2, false);
                yy += 10;
            }
            return;
        }
        boolean estimate = gv.more().estimate();
        if (estimate || st == State.HELD) {
            String lead = estimate ? tr("hub.estimate", "Die nächste Stufe, zum Vorsorgen. Mengen geschätzt, sie richten sich nach der Spielerzahl.")
                    : tr("hub.held", "Fast voll. Der Rest wird live im Event abgegeben.");
            Works.ink(g, font, Ui.fit(font, lead, right - x), x, y, estimate ? INK_FADE : INK_RED);
            if (in(mouseX, mouseY, x, y, right, y + 9) && inside && font.width(lead) > right - x) hover(lead);
            y += 12;
        }
        long total = 0;
        for (KwNetwork.ItemView it : gv.items()) total += it.need() * it.weight();
        boolean one = split >= pillars.size();
        int colw = one ? right - x : (right - x - 14) / 2;
        int[] yy = {y, y};
        for (int p = 0; p < pillars.size(); p++) {
            int c = one || p < split ? 0 : 1;
            int cx0 = x + c * (colw + 14), cx1 = cx0 + colw;
            Pillar pl = pillars.get(p);
            int py = yy[c];
            Works.ink(g, font, pl.name(), cx0, py, INK_FADE);
            Works.flourish(g, cx0 + font.width(pl.name()) + 4, py + 1, cx1);
            py += 12;
            for (KwNetwork.ItemView it : pl.items()) {
                boolean full = it.have() >= it.need();
                Works.slotItem(g, it.id(), cx0, py);
                String count = estimate ? tr("hub.about", "ca. %s", Ui.number(it.need())) : Ui.number(it.have()) + " / " + Ui.number(it.need());
                int cw = font.width(count);
                int lx = cx0 + 22;
                String wt = it.weight() > 1 ? "x" + Ui.number(it.weight()) : "";
                String name = itemName(it);
                String shown = Ui.fit(font, name, cx1 - lx - cw - 6 - (wt.isEmpty() ? 0 : font.width(wt) + 3));
                Works.ink(g, font, shown, lx, py, INK);
                if (!wt.isEmpty()) Works.ink(g, font, wt, lx + font.width(shown) + 3, py, WEIGHT);
                Works.ink(g, font, count, cx1 - cw, py, full && !estimate ? INK_GREEN : INK);
                if (!estimate) Works.inkBar(g, lx, py + 10, cx1, it.need() <= 0 ? 1 : it.have() / (double) it.need(), full, 7);
                if (inside && in(mouseX, mouseY, cx0, py - 1, cx1, py + 20)) itemTip(it, name, total, estimate);
                py += 21;
            }
            yy[c] = py;
        }
    }

    private void itemTip(KwNetwork.ItemView it, String name, long total, boolean estimate) {
        boolean full = it.have() >= it.need();
        int ip = it.need() <= 0 ? 100 : (int) Math.min(100, it.have() * 100 / it.need());
        int share = total <= 0 ? 0 : (int) Math.round(it.need() * it.weight() * 100.0 / total);
        List<Component> tip = new ArrayList<>();
        tip.add(Component.literal(name).withStyle(ChatFormatting.GOLD));
        tip.add(Component.literal(it.weight() > 1 ? tr("hub.item_weight", "Ein Stück zählt %s Punkte", Ui.number(it.weight())) : tr("hub.item_one", "Ein Stück zählt einen Punkt")).withStyle(ChatFormatting.YELLOW));
        tip.add(Component.literal(tr("hub.item_share", "Ganz: %s %% des Ziels", share)).withStyle(ChatFormatting.GRAY));
        if (!estimate) tip.add(Component.literal(full ? tr("hub.item_full", "%s %%, voll", ip)
                : tr("hub.item_missing", "%s %%, es fehlen noch %s Stück, %s Punkte", ip, Ui.number(it.need() - it.have()), Ui.number(it.missingPoints())))
                .withStyle(full ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        tip.add(Component.literal(it.id()).withStyle(ChatFormatting.DARK_GRAY));
        hover(tip);
    }

    /** "Deine Gaben": the player's points and place at the running goal, right aligned at y, with the face. */
    private void mine(GuiGraphics g, int right, int y) {
        var m = data.mine();
        String line = m.points() <= 0 ? tr("hub.mine_none", "Noch nichts gegeben")
                : tr("hub.mine_note", "Deine Gaben: %s Punkte, Platz %s von %s", Ui.number(m.points()), m.rank(), m.hands());
        int lw = font.width(line);
        Works.ink(g, font, line, right - lw, y, INK2);
        ownFace(g, right - lw - 12, y - 1, 8);
    }

    private void ownFace(GuiGraphics g, int x, int y, int size) {
        if (minecraft.player != null) PlayerFaceRenderer.draw(g, minecraft.player.getSkin(), x, y, size);
        else Heads.face(g, minecraft.getUser().getName(), x, y, size, PAPER[3]);
    }

    // ---- ranking: the player's card and the rack of punch cards -------------------------------------

    /** A row of the rack: place, name, points, and whether it is the player's own. */
    private record Row(int place, String name, long points, boolean mine) {
    }

    private void drawRanks(GuiGraphics g, int mouseX, int mouseY) {
        KwNetwork.GoalView run = running();
        var m = data.mine();
        var board = m.board();
        String me = minecraft.getUser().getName();
        UUID myId = minecraft.getUser().getProfileId();
        int cw = narrow() ? Math.max(112, Math.min(150, (ix1 - ix0 - 26) * 45 / 100)) : 150;
        int cx0 = ix0 + 8, cyTop = cy0 + 8, ch = cy1 - cy0 - 16;
        // the player's own card, large, on the left
        Works.blit(g, Works.sprite("card_own"), cx0, cyTop, cw, ch);
        g.fill(cx0 + 1, cyTop + 1, cx0 + cw - 3, cyTop + 14, REDS[1]);
        g.fill(cx0 + 1, cyTop + 1, cx0 + cw - 3, cyTop + 2, REDS[0]);
        Works.onWood(g, font, tr("hub.card", "Deine Karte"), cx0 + 6, cyTop + 4, CREAM);
        int x = cx0 + 7, right = cx0 + cw - 9;
        int y = cyTop + 20;
        g.fill(x, y, x + 20, y + 20, PAPER[3]);
        ownFace(g, x + 2, y + 2, 16);
        g.drawString(font, Works.bold(Works.fitBold(font, me, right - x - 26)), x + 26, y + 2, INK, false);
        Works.ink(g, font, Ui.fit(font, m.points() > 0 ? tr("hub.points", "%s Punkte", Ui.number(m.points())) : tr("hub.mine_none", "Noch nichts gegeben"), right - x - 26), x + 26, y + 12, INK2);
        y += 26;
        String placeLine = run == null ? tr("hub.ranks_none", "Gerade läuft kein Ziel.") : m.rank() > 0 ? tr("hub.place", "Platz %s von %s", m.rank(), m.hands()) : tr("hub.no_place", "Noch ohne Platz");
        Works.ink(g, font, Ui.fit(font, placeLine, right - x), x, y, INK);
        y += 11;
        // what has to go when the card is short: first the share, then the leaders of the pillars
        int cardBottom = cyTop + ch;
        int champTop = cardBottom - 48;
        int endPlain = y + 4 + 11 + 18 + 9, endShare = y + 15 + 11 + 18 + 9;
        boolean champs = run != null && !board.champions().isEmpty() && endPlain + 4 <= champTop;
        boolean share = run != null && m.points() > 0 && (champs ? endShare + 4 <= champTop : endShare <= cardBottom - 4);
        if (share) {
            long obelisk = 0;
            for (KwNetwork.ItemView it : run.items()) obelisk += Math.min(it.have(), it.need()) * it.weight();
            long pct = obelisk <= 0 ? 0 : m.points() * 100 / obelisk;
            Works.ink(g, font, Ui.fit(font, tr("hub.share", "Anteil: %s %% des Obelisken", pct), right - x), x, y, INK2);
            y += 15;
        } else {
            y += 4;
        }
        // the daily gift: seven fields, a hole punched for every day in a row
        Works.ink(g, font, tr("hub.daily", "Tagesgabe"), x, y, INK_FADE);
        y += 11;
        int fs = Math.min(19, (right - x + 2) / 7);
        for (int k = 0; k < 7; k++) {
            int bx = x + k * fs;
            boolean punched = k < m.streak();
            g.fill(bx, y, bx + fs - 2, y + 1, INK_FADE);
            g.fill(bx, y + 12, bx + fs - 2, y + 13, INK_FADE);
            g.fill(bx, y, bx + 1, y + 13, INK_FADE);
            g.fill(bx + fs - 3, y, bx + fs - 2, y + 13, INK_FADE);
            String s = Integer.toString(k + 1);
            int mid = bx + (fs - 2) / 2;
            Works.ink(g, font, s, mid + 1 - font.width(s) / 2, y + 3, punched ? PAPER[3] : INK_FADE);
            if (punched) Works.blit(g, Works.sprite("punch"), mid - 4, y + 2, 9, 9);
        }
        if (in(mouseX, mouseY, x, y, x + 7 * fs, y + 13)) hover(tr("hub.mine_tip2", "Die Tagesgabe zählt, wenn du jeden Tag etwas abgibst"));
        y += 18;
        String streak = m.streak() == 1 ? tr("hub.streak_one", "1 Tag in Folge") : tr("hub.streak_short", "%s Tage in Folge", m.streak());
        Works.ink(g, font, Ui.fit(font, streak, right - x), x, y, INK2);
        // the first of each pillar, under a pencilled line at the card's foot
        if (champs) {
            int yc = cyTop + ch - 44;
            g.fill(x, yc - 4, right, yc - 3, PAPER[3]);
            Works.ink(g, font, Ui.fit(font, tr("hub.champions", "Vorn in den Säulen"), right - x), x, yc, INK_FADE);
            yc += 11;
            for (String c : board.champions()) {
                String[] p = c.split("\\|", 3);
                if (p.length < 3 || yc + 9 > cyTop + ch - 4) continue;
                String ps = Ui.number(parse(p[2]));
                String pn = Ui.fit(font, pillarName(run, p[0]), 40);
                Works.ink(g, font, pn, x, yc + 1, INK2);
                Heads.face(g, p[1], x + 44, yc, 8, PAPER[3]);
                Works.ink(g, font, Ui.fit(font, p[1], right - x - 60 - font.width(ps)), x + 56, yc + 1, INK);
                Works.ink(g, font, ps, right - font.width(ps), yc + 1, INK);
                yc += 11;
            }
        }
        if (in(mouseX, mouseY, cx0, cyTop, cx0 + cw, cyTop + 46)) {
            hover(tr("hub.mine_tip", "Punkte: Stück mal Gewicht, wie der Balken zählt"), tr("hub.mine_tip2", "Die Tagesgabe zählt, wenn du jeden Tag etwas abgibst"));
        }
        // the rack: the most diligent hands, a card each in its pocket
        int rx0 = cx0 + cw + 10, rx1 = ix1 - 8, ry0 = cy0 + 8, ry1 = cy1 - 8;
        Works.recess(g, rx0, ry0, rx1, ry1);
        List<Row> rows = new ArrayList<>();
        String head;
        if (run != null) {
            head = tr("hub.ranks_running", "Die fleißigsten Hände: %s", title(run));
            boolean seen = false;
            for (String t : board.top()) {
                String[] p = t.split("\\|", 3);
                if (p.length < 3) continue;
                boolean mine = p[0].equals(myId.toString()) || p[1].equals(me);
                seen |= mine;
                rows.add(new Row(rows.size() + 1, p[1], parse(p[2]), mine));
            }
            // a player below the ten sees the first nine and their own card
            if (!seen && m.rank() > 0 && m.points() > 0) {
                while (rows.size() > 9) rows.remove(rows.size() - 1);
                rows.add(new Row(m.rank(), me, m.points(), true));
            }
        } else {
            // nothing runs: the last stage that is done keeps its names
            KwNetwork.GoalView last = null;
            for (KwNetwork.GoalView gv : data.goals()) if (!gv.more().top().isEmpty()) last = gv;
            head = last == null ? tr("hub.ranks_none", "Gerade läuft kein Ziel.") : tr("hub.ranks_done", "Die fleißigsten Hände: %s (geschafft)", title(last));
            if (last != null) {
                for (String t : last.more().top()) {
                    int bar = t.lastIndexOf('|');
                    if (bar > 0) rows.add(new Row(rows.size() + 1, t.substring(0, bar), parse(t.substring(bar + 1)), t.substring(0, bar).equals(me)));
                }
            }
        }
        Works.onWood(g, font, Ui.fit(font, head, rx1 - rx0 - 16), rx0 + 8, ry0 + 6, ON_WOOD_HEAD);
        int y0 = ry0 + 20;
        if (rows.isEmpty()) {
            if (run != null) {
                int yy = y0 + 4;
                for (var line : font.split(Component.literal(tr("hub.ranks_empty", "Noch hat niemand etwas gegeben. Der erste Platz ist frei.")), rx1 - rx0 - 16)) {
                    g.drawString(font, line, rx0 + 8, yy, ON_WOOD_SOFT, true);
                    yy += 10;
                }
            }
            rackMax = 0;
            return;
        }
        int step = Math.min(16, (ry1 - 6 - y0) / 10);
        if (step < 14) step = 14;
        rackMax = Math.max(0, rows.size() * step + 4 - (ry1 - 2 - y0));
        rackScroll = clamp(rackScroll, rackMax);
        boolean scrolls = rackMax > 0;
        if (scrolls) scissor(g, rx0 + 1, y0 - 1, rx1 - 1, ry1 - 1);
        long best = Math.max(1, rows.get(0).points());
        y = y0 - rackScroll;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int place = row.place();
            int cxr = rx0 + 8 + (row.mine() ? 6 : 0), cwid = rx1 - rx0 - 16;
            String band = place <= 3 ? new String[]{"gold", "silver", "bronze"}[place - 1] : row.mine() ? "mine" : "plain";
            Works.blit(g, Works.sprite("card_" + band), cxr, y, cwid, step + 1);
            if (row.mine()) g.fill(cxr + 1, y + 3, cxr + cwid - 3, y + step - 1, Works.mix(PAPER[0], GLOW[1], 0.45));
            String rank = Integer.toString(place);
            if (place <= 3) g.drawString(font, Works.bold(rank), cxr + 16 - Works.boldWidth(font, rank), y + 4, INK_RED, false);
            else Works.ink(g, font, rank, cxr + 16 - font.width(rank), y + 4, INK2);
            if (row.mine()) ownFace(g, cxr + 21, y + 4, 8);
            else Heads.face(g, row.name(), cxr + 21, y + 4, 8, PAPER[3]);
            String ps = Ui.number(row.points());
            int psx = cxr + cwid - 8 - font.width(ps);
            int bx0 = cxr + 120, bx1 = cxr + cwid - 48;
            boolean gauge = bx1 - bx0 >= 16;
            // without the gauge the pocket's clip moves beside the points, and the name stops before it
            int clipX = gauge ? cxr + cwid / 2 - 5 : psx - 14;
            int nameRoom = (gauge ? bx0 : place <= 3 ? clipX : psx) - 6 - (cxr + 33);
            String shown = Ui.fit(font, row.name(), nameRoom);
            if (row.mine()) g.drawString(font, Works.bold(Works.fitBold(font, row.name(), nameRoom)), cxr + 33, y + 4, INK, false);
            else Works.ink(g, font, shown, cxr + 33, y + 4, INK);
            Works.ink(g, font, ps, psx, y + 4, place == 1 ? INK_RED : INK);
            if (gauge) {
                // a thin gauge of how far behind the first
                g.fill(bx0, y + 7, bx1, y + 10, PAPER[3]);
                g.fill(bx0, y + 7, bx0 + (int) ((bx1 - bx0) * Math.min(1.0, row.points() / (double) best)), y + 10, row.mine() ? 0xFF6f9fd0 : WASH_BRASS[1]);
            }
            // the pocket of the rack holds the card's foot
            g.fill(cxr - 2, y + step - 3, cxr + cwid + 2, y + step + 1, DARK);
            g.fill(cxr - 1, y + step - 2, cxr + cwid + 1, y + step, BRASS[3]);
            g.fill(cxr - 1, y + step - 2, cxr + cwid + 1, y + step - 1, BRASS[1]);
            if (place <= 3) Works.blit(g, Works.sprite("holder_" + band), clipX, y + step - 4, 10, 7);
            if (in(mouseX, mouseY, cxr, Math.max(y, y0), cxr + cwid, Math.min(y + step, ry1)) && shown.length() < row.name().length()) hover(row.name());
            y += step;
        }
        if (scrolls) {
            g.disableScissor();
            woodScroll(g, rx1 - 4, y0, ry1 - 3, rackScroll, rackMax);
        }
    }

    // ---- options: the switch board ------------------------------------------------------------------

    /** A module of the switch board. */
    private record Module(String kind, String title, String tip, String longTip, boolean on, Runnable run) {
    }

    private void drawOptions(GuiGraphics g, int mouseX, int mouseY) {
        boolean german = minecraft.options.languageCode.startsWith("de");
        int clouds = (int) KronwerkeClientConfig.cloudHeight();
        List<Module> mods = List.of(
                new Module("lang", tr("hub.opt_lang", "Sprache"), tr("hub.opt_lang_short", "Wechselt sofort."), tr("hub.opt_lang_tip", "Menüs, Hinweise, Quests. Wechselt sofort."), german,
                        () -> language(german ? "en_us" : "de_de")),
                new Module("toggle", tr("hub.opt_bar", "Leiste des Ziels"), tr("hub.opt_bar_short", "Der Balken oben im Bild."), tr("hub.opt_bar_tip", "Der Balken oben am Bildschirm, der zeigt, wie weit die Stufe ist."),
                        data.mine().board().bar(), () -> send("bar")),
                new Module("toggle", tr("hub.opt_soft", "Sanftes Licht"), tr("hub.opt_soft_short", "Weniger Blitze beim Ritus."), tr("hub.opt_soft_tip", "Weniger Blitze, Wackeln und Flackern beim Ritus des Obelisken."),
                        KronwerkeClientConfig.fewerFlashes(), () -> flip(KronwerkeClientConfig.FEWER_FLASHES)),
                new Module("toggle", tr("hub.opt_load", "Bewegtes Ladebild"), tr("hub.opt_load_short", "Aus, falls das Spiel hakt."), tr("hub.opt_load_tip", "Das Bild bewegt sich beim Betreten. Aus, falls das Spiel dabei hakt."),
                        KronwerkeClientConfig.loadPictures(), () -> flip(KronwerkeClientConfig.LOAD_PICTURES)),
                new Module("toggle", tr("hub.opt_music", "Menümusik"), tr("hub.opt_music_short", "Im Menü und beim Verbinden."), tr("hub.opt_music_tip", "Kronwerkes ruhige Musik im Menü und beim Verbinden."),
                        KronwerkeClientConfig.menuMusic(), () -> flip(KronwerkeClientConfig.MENU_MUSIC)),
                new Module("clouds", tr("hub.opt_clouds", "Höhe der Wolken"), "", tr("hub.opt_clouds_tip", "Vanilla: 192. Hier wird bis 608 gebaut, darum 448."), false, null));
        int gap = 8;
        int mw = (ix1 - ix0 - 3 * gap) / 2;
        int by = cy1 - (small() ? 24 : 26);
        int mh = Math.min(48, (by - 6 - (cy0 + gap) - 2 * 5) / 3);
        boolean full = mh >= 44;
        for (int k = 0; k < mods.size(); k++) {
            Module mod = mods.get(k);
            int x0 = ix0 + gap + (k % 2) * (mw + gap);
            int y0 = cy0 + gap + (k / 2) * (mh + 5);
            boolean over = in(mouseX, mouseY, x0, y0, x0 + mw, y0 + mh);
            Works.enamel(g, x0, y0, mw, mh, false);
            // the language's knob has its two letters beside it where the module is too low for them above it;
            // on a narrow board the controls keep only themselves, the words say the state
            boolean knobAbove = mh >= 40, slim = mw < 170;
            int ctrl = mod.kind().equals("clouds") ? 0 : mod.kind().equals("lang") ? (slim ? 26 : knobAbove ? 46 : 54) : (slim ? 28 : 46);
            if (ctrl > 0) g.fill(x0 + mw - ctrl, y0 + 3, x0 + mw - ctrl + 1, y0 + mh - 3, ENAMEL[2]);
            int textW = mw - ctrl - 12;
            int ty = full ? y0 + 8 : y0 + Math.max(4, (mh - 19) / 2);
            String title = Works.fitBold(font, mod.title(), mod.kind().equals("clouds") ? textW - 40 : textW);
            g.drawString(font, Works.bold(title), x0 + 7, ty, over && mod.run() != null ? INK_RED : INK, false);
            switch (mod.kind()) {
                case "toggle" -> {
                    boolean on = mod.on();
                    if (full) Works.ink(g, font, Ui.fit(font, mod.tip(), textW), x0 + 7, y0 + 21, INK2);
                    Works.ink(g, font, on ? tr("hub.on", "An") : tr("hub.off", "Aus"), x0 + 7, full ? y0 + 33 : ty + 11, on ? INK_GREEN : INK_FADE);
                    int tx = x0 + mw - ctrl + 8, tyy = full ? y0 + 14 : y0 + (mh - 20) / 2;
                    Works.toggle(g, tx, tyy, on);
                    if (!slim) Works.lamp(g, on ? "green" : "off", tx + 19, tyy + 5);
                }
                case "lang" -> {
                    Works.ink(g, font, german ? "Deutsch" : "English", x0 + 7, full ? y0 + 21 : ty + 11, INK_RED);
                    if (full) Works.ink(g, font, Ui.fit(font, mod.tip(), textW), x0 + 7, y0 + 33, INK2);
                    int kx = x0 + mw - ctrl + 15;
                    if (slim) {
                        Works.blit(g, Works.sprite(german ? "knob_de" : "knob_en"), x0 + mw - ctrl + 5, y0 + (mh - 17) / 2, 17, 17);
                    } else if (knobAbove) {
                        Works.blit(g, Works.sprite(german ? "knob_de" : "knob_en"), kx, y0 + 20, 17, 17);
                        Works.ink(g, font, "DE", kx - 5, y0 + 8, german ? INK : INK_FADE);
                        Works.ink(g, font, "EN", kx + 11, y0 + 8, german ? INK_FADE : INK);
                    } else {
                        int ky = y0 + (mh - 17) / 2;
                        Works.blit(g, Works.sprite(german ? "knob_de" : "knob_en"), kx, ky, 17, 17);
                        Works.ink(g, font, "DE", kx - 13, ky + 5, german ? INK : INK_FADE);
                        Works.ink(g, font, "EN", kx + 19, ky + 5, german ? INK_FADE : INK);
                    }
                }
                default -> drawClouds(g, x0, y0, mw, mh, full, clouds, mouseX, mouseY);
            }
            if (mod.run() != null) {
                hits.add(new Hit(x0, y0, x0 + mw, y0 + mh, () -> {
                    sound(true, 1.4f);
                    mod.run().run();
                }));
            }
            if (over) {
                List<Component> tip = new ArrayList<>();
                tip.add(Component.literal(mod.title()).withStyle(ChatFormatting.GOLD));
                tip.addAll(lines(mod.longTip(), 240));
                hover(tip);
            }
        }
        // the game's own options are the buttons below; beside them a word on what this page is
        String opt = tr("hub.opt_game", "Spieloptionen"), keys = tr("hub.opt_keys", "Tastenbelegung");
        int hx = ix0 + gap + font.width(opt) + 32 + font.width(keys) + 32 + 14;
        String hint = tr("hub.opt_hint", "Was nur dein Spiel betrifft.");
        if (hx + font.width(hint) <= ix1 - 8 && !messageShown()) Works.onWood(g, font, hint, hx, by + 5, ON_WOOD_SOFT);
    }

    /** The cloud height as a lever that stops at five notches. */
    private void drawClouds(GuiGraphics g, int x0, int y0, int mw, int mh, boolean full, int clouds, int mouseX, int mouseY) {
        int sw = mw - 24, sx = x0 + 12;
        int sy = full ? y0 + 23 : y0 + mh - 13;
        int current = 0;
        for (int k = 0; k < CLOUDS.length; k++) if (Math.abs(CLOUDS[k] - clouds) < Math.abs(CLOUDS[current] - clouds)) current = k;
        g.fill(sx, sy + 3, sx + sw, sy + 6, DARK);
        g.fill(sx, sy + 2, sx + sw, sy + 3, BRASS[4]);
        g.fill(sx, sy + 6, sx + sw, sy + 7, BRASS[2]);
        for (int k = 0; k < CLOUDS.length; k++) {
            int nx = sx + 2 + (sw - 5) * k / (CLOUDS.length - 1);
            g.fill(nx, sy, nx + 2, sy + 3, DARK);
            g.fill(nx, sy + 6, nx + 2, sy + 9, DARK);
        }
        for (int k = 0; k < CLOUDS.length; k++) {
            int mx = sx + 2 + (sw - 5) * k / (CLOUDS.length - 1);
            String s = Integer.toString(CLOUDS[k]);
            if (full) {
                if (k == current) g.drawString(font, Works.bold(s), mx + 1 - Works.boldWidth(font, s) / 2, sy + 11, INK_RED, false);
                else Works.ink(g, font, s, mx + 1 - font.width(s) / 2, sy + 11, INK2);
            }
            if (k == current) Works.blit(g, Works.sprite("slider_knob"), mx - 3, sy - 2, 9, 13);
        }
        String note = tr("hub.opt_clouds_vanilla", "Vanilla 192");
        int ny = full ? y0 + 8 : y0 + Math.max(4, (mh - 19) / 2);
        if (full) {
            Works.ink(g, font, note, x0 + mw - 7 - font.width(note), ny, INK_FADE);
        } else {
            String v = Integer.toString(CLOUDS[current]);
            g.drawString(font, Works.bold(v), x0 + mw - 7 - Works.boldWidth(font, v), ny, INK_RED, false);
        }
        hits.add(new Hit(sx - 4, sy - 3, sx + sw + 4, sy + 12, () -> {
            sliding = true;
            cloudsAt(clickX);
        }));
    }

    private void cloudsAt(int mouseX) {
        int gap = 8;
        int mw = (ix1 - ix0 - 3 * gap) / 2;
        int sx = ix0 + gap + mw + gap + 12, sw = mw - 24;
        int best = 0;
        for (int k = 0; k < CLOUDS.length; k++) {
            int nx = sx + 2 + (sw - 5) * k / (CLOUDS.length - 1);
            int bx = sx + 2 + (sw - 5) * best / (CLOUDS.length - 1);
            if (Math.abs(nx + 1 - mouseX) < Math.abs(bx + 1 - mouseX)) best = k;
        }
        if ((int) KronwerkeClientConfig.cloudHeight() != CLOUDS[best]) {
            KronwerkeClientConfig.CLOUD_HEIGHT.set(CLOUDS[best]);
            KronwerkeClientConfig.SPEC.save();
            sound(true, 1.6f);
        }
    }

    private static void flip(net.neoforged.neoforge.common.ModConfigSpec.BooleanValue v) {
        v.set(!v.get());
        KronwerkeClientConfig.SPEC.save();
    }

    /** The language changes at once; the screen is built again so every label follows. */
    private void language(String code) {
        LanguageScreen.apply(code);
        rebuildWidgets();
    }

    // ---- help: the operating manual and the command tickets -------------------------------------------

    private int helpSplit() {
        int sheetW = narrow() ? (ix1 - ix0 - 26) * 52 / 100 : 224;
        return ix0 + 8 + sheetW;
    }

    private void drawHelp(GuiGraphics g, int mouseX, int mouseY) {
        int nx0 = ix0 + 8, nx1 = helpSplit(), ny0 = cy0 + 8, ny1 = cy1 - 6;
        Works.sheet(g, nx0, ny0, nx1, ny1);
        int x = nx0 + 12, right = nx1 - 12;
        int y = ny0 + 9;
        g.drawString(font, Works.bold(Works.fitBold(font, tr("hub.manual", "Betriebsanleitung"), right - x)), x, y, INK_RED, false);
        y += 11;
        Works.ink(g, font, Ui.fit(font, tr("hub.help_give", "So gibst du ab"), right - x), x, y, INK2);
        y += 14;
        String[] steps = {tr("hub.manual1", "Rechtsklick auf den Obelisken am Spawn, den Stapel in der Hand. Schleichen gibt alles Passende."),
                tr("hub.manual2", "Nur von Hand: kein Befehl, kein Knopf, keine Maschine gibt für dich ab."),
                tr("hub.manual3", "/kw undo holt eine Gabe zehn Sekunden lang zurück.")};
        int tw = right - x - 14;
        int need = 0;
        for (String s : steps) need += font.split(Component.literal(s), tw).size() * 10 + 5;
        int top = y, bottom = ny1 - 6;
        manualMax = Math.max(0, top + need - bottom);
        manualScroll = clamp(manualScroll, manualMax);
        if (manualMax > 0) scissor(g, nx0 + 2, top - 1, nx1 - 4, bottom);
        y -= manualScroll;
        for (int k = 0; k < steps.length; k++) {
            Works.blit(g, Works.sprite("step"), x - 1, y - 1, 11, 11);
            String num = Integer.toString(k + 1);
            Works.ink(g, font, num, x + 5 - font.width(num) / 2, y + 1, ENGRAVE);
            for (var line : font.split(Component.literal(steps[k]), tw)) {
                g.drawString(font, line, x + 14, y, INK, false);
                y += 10;
            }
            y += 5;
        }
        if (manualMax > 0) {
            g.disableScissor();
            int sx = nx1 - 8;
            for (int yy = top; yy < bottom; yy += 2) Works.px(g, sx, yy, PAPER[4]);
            int th = Math.max(8, (bottom - top) * (bottom - top) / (bottom - top + manualMax));
            g.fill(sx - 1, top + (bottom - top - th) * manualScroll / manualMax, sx + 2, top + (bottom - top - th) * manualScroll / manualMax + th, INK2);
        }
        // the sketch: a stack carried to the obelisk, where there is room under the steps
        int sy = ny1 - 58;
        if (manualMax == 0 && y <= sy && right - x >= 120) {
            Works.blit(g, Works.sprite("obelisk"), right - 30 - 13, sy - 9, 27, 60);
            KwNetwork.GoalView run = running();
            String item = run != null && !run.items().isEmpty() ? run.items().get(0).id() : "minecraft:gold_ingot";
            g.renderItem(Ui.icon(item), right - 96, sy + 22);
            for (int k = 0; k < 9; k++) {
                double t = k / 8.0;
                Works.px(g, (int) (right - 76 + t * 32), (int) (sy + 22 - Math.sin(t * Math.PI) * 14 + t * 4), INK_FADE);
            }
            Works.ink(g, font, tr("hub.right_click", "Rechtsklick"), right - 110, sy + 42, INK2);
        }
        // the tickets: one per command, a click puts it into the chat
        int tx0 = nx1 + 10, tx1 = ix1 - 8;
        if (tx1 - tx0 < 40) return;
        Works.onWood(g, font, tr("hub.help_cmds", "Befehle"), tx0, cy0 + 8, ON_WOOD_HEAD);
        String hint = tr("hub.cmd_hint", "Klick: in den Chat");
        int hw = tx1 - tx0 - font.width(tr("hub.help_cmds", "Befehle")) - 10;
        if (hw > 30) {
            String hs = Ui.fit(font, hint, hw);
            Works.onWood(g, font, hs, tx1 - font.width(hs), cy0 + 8, ON_WOOD_SOFT);
        }
        List<String[]> cmds = new ArrayList<>();
        cmds.add(new String[]{"/kw goals", tr("hub.cmd_goals", "Was der Obelisk braucht"), tr("help.goals", "Was der Obelisk gerade braucht und wie weit wir sind")});
        cmds.add(new String[]{"/kw top", tr("hub.cmd_top", "Die fleißigsten Hände"), tr("help.top", "Die fleißigsten Hände beim laufenden Ziel")});
        cmds.add(new String[]{"/kw undo", tr("hub.cmd_undo", "Holt die letzte Gabe zurück"), tr("help.undo", "Gibt die Gabe der letzten zehn Sekunden zurück")});
        cmds.add(new String[]{"/kw bar", tr("hub.cmd_bar", "Leiste des Ziels an oder aus"), tr("help.bar", "Blendet die Leiste des Ziels aus oder wieder ein")});
        cmds.add(new String[]{"/kw ignore ", tr("hub.cmd_ignore", "Chat eines Spielers aus"), tr("help.ignore", "Blendet den Chat eines Spielers aus, auf allen Servern")});
        if (data.streamer()) cmds.add(new String[]{"/kw menu", tr("hub.cmd_menu", "Deine Whitelist"), tr("help.menu", "Deine Whitelist: Plätze, Köpfe, Einladen und Entfernen")});
        cmds.add(new String[]{"/kw help", tr("hub.help_all", "Alle Befehle im Chat"), tr("hub.help_all", "Alle Befehle im Chat")});
        int ty0 = cy0 + 21, ty1 = cy1 - 4;
        int step = Math.min(25, (ty1 - 2 - ty0) / cmds.size());
        boolean twoLines = step >= 23;
        if (step < 13) step = 13;
        ticketMax = Math.max(0, cmds.size() * step - (ty1 - ty0));
        ticketScroll = clamp(ticketScroll, ticketMax);
        if (ticketMax > 0) scissor(g, tx0 - 2, ty0 - 1, tx1 + 3, ty1);
        y = ty0 - ticketScroll;
        for (String[] c : cmds) {
            int th = step - 2;
            boolean over = in(mouseX, mouseY, tx0, Math.max(y, ty0), tx1, Math.min(y + th, ty1));
            Works.ticket(g, tx0, y, tx1 - tx0, th, over);
            String shown = c[0].endsWith(" ") ? c[0] + tr("hub.cmd_name", "<Name>") : c[0];
            if (twoLines) {
                Works.ink(g, font, shown, tx0 + 9, y + 2, INK_RED);
                Works.ink(g, font, Ui.fit(font, c[1], tx1 - tx0 - 18), tx0 + 9, y + 12, INK2);
            } else {
                int cy = y + (th - 8) / 2;
                Works.ink(g, font, shown, tx0 + 9, cy, INK_RED);
                int dx = tx0 + 9 + font.width(shown) + 8, room = tx1 - 6 - dx;
                if (room > 30) Works.ink(g, font, Ui.fit(font, c[1], room), dx, cy, INK2);
            }
            if (over) {
                hover(List.of(Component.literal(shown).withStyle(ChatFormatting.GOLD), Component.literal(c[2]),
                        Component.literal(tr("help.click", "Klicken, um den Befehl in den Chat zu setzen")).withStyle(ChatFormatting.DARK_GRAY)));
                hits.add(new Hit(tx0, Math.max(y, ty0), tx1, Math.min(y + th, ty1), () -> {
                    sound(false, 1.2f);
                    minecraft.setScreen(new ChatScreen(c[0]));
                }));
            }
            y += step;
        }
        if (ticketMax > 0) {
            g.disableScissor();
            woodScroll(g, tx1 + 3, ty0, ty1, ticketScroll, ticketMax);
        }
    }

    /** A scroll mark on the wood: a dark groove and a brass slider in it, for a list that runs on below. */
    private void woodScroll(GuiGraphics g, int x, int y0, int y1, int scroll, int max) {
        g.fill(x, y0, x + 2, y1, DARK);
        int th = Math.max(8, (y1 - y0) * (y1 - y0) / (y1 - y0 + max));
        int ty = y0 + (y1 - y0 - th) * scroll / Math.max(1, max);
        g.fill(x, ty, x + 2, ty + th, BRASS[2]);
        g.fill(x, ty, x + 1, ty + th, BRASS[1]);
    }
}
