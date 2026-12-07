package de.kronwerke.core.client;

import de.kronwerke.core.client.ui.FlatButton;
import de.kronwerke.core.client.ui.KwScreen;
import de.kronwerke.core.client.ui.Ui;
import de.kronwerke.core.client.ui.Works;
import de.kronwerke.core.net.KwNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/**
 * The admin panel, /kw admin. Five tabs down the left side: the season and the worlds, the
 * goals, the streamers with their slots, the obelisk, and the players online. Every button
 * sends one operation to the server and the panel comes back with the result in the line at
 * the bottom. Buttons that cannot be undone need a second click.
 */
public final class AdminScreen extends KwScreen {
    private static final String[] TABS = {"Übersicht", "Ziele", "Team", "Obelisk", "Spieler", "Server"};
    private static final String[] TAB_TIPS = {"Season, Testwelt, du selbst", "Die Stufen steuern", "Streamer, Season 1 und ihre Plätze", "Bauen und die Rangliste",
            "Wer gerade online ist", "Startsperre, Warteschlange, Sperren, Netzwerk"};
    private static final ItemStack[] ICONS = {new ItemStack(Items.CLOCK), new ItemStack(Items.BEACON),
            new ItemStack(Items.PLAYER_HEAD), new ItemStack(Items.AMETHYST_CLUSTER), new ItemStack(Items.COMPASS), new ItemStack(Items.REPEATER)};
    private static final int SIDE = 104, FOOT = 30, ROW = 24, REFRESH_W = 100;

    private static int tab;
    private KwNetwork.AdminPayload data;
    private int cx, cw, listTop, listBottom, scroll, contentH;
    private EditBox target;
    private String targetText = "";

    private AdminScreen(KwNetwork.AdminPayload data) {
        super(Component.literal("Admin"));
        this.data = data;
    }

    public static void receive(KwNetwork.AdminPayload payload) {
        if (payload.tab() >= 0) tab = payload.tab();
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AdminScreen s) {
            s.data = payload;
            s.rebuildWidgets();
        } else {
            mc.setScreen(new AdminScreen(payload));
        }
    }

    @Override
    protected int panelWidth() {
        return 556;
    }

    @Override
    protected int panelHeight() {
        return 328;
    }

    /** The board's left edge, its width and its foot, where the old panel's edges were. */
    private int lx() {
        return left + 8;
    }

    private int iw() {
        return w - 16;
    }

    private int bot() {
        return top + h - 8;
    }

    /** The room a tab's heading takes: two lines and a rule, or one line on a window too low for the full panel. */
    private int headH() {
        return h < panelHeight() ? 22 : 36;
    }

    private void send(String op, String arg) {
        PacketDistributor.sendToServer(new KwNetwork.ActionPayload("adm", arg.isEmpty() ? op : op + "|" + arg));
    }

    private void sendRaw(String action, String arg) {
        PacketDistributor.sendToServer(new KwNetwork.ActionPayload(action, arg));
    }

    private String me() {
        return Minecraft.getInstance().getUser().getName();
    }

    @Override
    protected void init() {
        super.init();
        cx = lx() + SIDE + 12;
        cw = lx() + iw() - 12 - cx;
        listTop = top + HEAD + headH() - 2;
        listBottom = bot() - FOOT - 6;
        if (target != null) targetText = target.getValue();
        target = null;
        if (side()) tab = 4; // a side world's panel has only the players
        switch (tab) {
            case 0 -> initOverview();
            case 1 -> initGoals();
            case 2 -> initTeam();
            case 3 -> initObelisk();
            case 5 -> initServer();
            default -> initPlayers();
        }
        // the team's footer is full with its field and buttons: there the refresh keeps only its compass
        int rw = tab == 2 ? 24 : REFRESH_W;
        addRenderableWidget(FlatButton.of(lx() + iw() - 12 - rw, bot() - FOOT + 6, rw, tab == 2 ? "" : "Aktualisieren", () -> send("refresh", "")).icon(new ItemStack(Items.RECOVERY_COMPASS))
                .tip(tab == 2 ? new String[]{"Aktualisieren", "Holt den Stand neu vom Server"} : new String[]{"Holt den Stand neu vom Server"}));
    }

    // ---- tabs --------------------------------------------------------------------------

    private int y0() {
        return top + HEAD + headH();
    }

    /**
     * A vertical offset in the overview and server tabs, pressed together on a small window
     * (240 pixels high at the GUI scale), so the last row stays above the footer.
     */
    private int s(int dy) {
        double room = bot() - FOOT - 4 - 20 - y0(); // the lowest row is a button, 20 high
        double k = Math.min(1.0, Math.max(0.6, room / 154.0));
        return (int) Math.round(dy * k);
    }

    private void initOverview() {
        int y = y0() + s(38);
        if (data.seasonRunning()) {
            addRenderableWidget(FlatButton.confirm(cx, y, 170, "Zurück zur Vorbereitung", "Wirklich pausieren?", FlatButton.Style.NORMAL, () -> send("season_pause", ""))
                    .icon(new ItemStack(Items.CLOCK)).tip("Discord und Website zeigen wieder Work in Progress", "Der Fortschritt bleibt"));
        } else if (data.seasonNumber() > 0) {
            // paused: going on is the button; a new season needs its number typed
            addRenderableWidget(FlatButton.of(cx, y, 170, "Season fortsetzen", () -> send("season_resume", ""))
                    .icon(new ItemStack(Items.CLOCK)).tip("Season " + data.seasonNumber() + " läuft weiter", "Nichts wird zurückgesetzt"));
            int next = data.seasonNumber() + 1;
            seasonNo = new EditBox(font, cx + 180, y + 5, 24, 10, Component.literal("Nummer"));
            seasonNo.setBordered(false);
            seasonNo.setTextColor(Ui.TEXT);
            seasonNo.setMaxLength(3);
            seasonNo.setHint(Component.literal(Integer.toString(next)).withColor(Works.ON_WOOD_FAINT & 0xFFFFFF));
            addRenderableWidget(seasonNo);
            addRenderableWidget(FlatButton.confirm(cx + 208, y, 110, "Neue Season", "Alles auf null?", FlatButton.Style.DANGER, () -> send("season_start", seasonNo.getValue().trim()))
                    .tip("Setzt jedes Ziel, jede Rangliste und jedes Kit zurück", "Erst " + next + " links eintippen, dann zweimal klicken"));
        } else {
            addRenderableWidget(FlatButton.confirm(cx, y, 170, "Season starten", "Sicher? Alles auf null", FlatButton.Style.PRIMARY, () -> send("season_start", ""))
                    .icon(new ItemStack(Items.NETHER_STAR)).tip("Setzt jedes Ziel, jede Rangliste und jedes Kit zurück", "Zweiter Klick startet"));
        }
        y = y0() + s(80 + 26);
        int[] bw = three(FlatButton.widthFor(false, "Testwelt"), FlatButton.widthFor(false, "Neu bauen", "Alles neu bauen?"), FlatButton.widthFor(false, "Zum Spawn"));
        addRenderableWidget(FlatButton.of(cx, y, bw[0], "Testwelt", () -> send("tw_go", "")).icon(new ItemStack(Items.GRASS_BLOCK)).tip("Teleportiert dich in die Testwelt"));
        addRenderableWidget(FlatButton.confirm(cx + bw[0] + 6, y, bw[1], "Neu bauen", "Alles neu bauen?", FlatButton.Style.NORMAL, () -> send("tw_rebuild", "")).icon(new ItemStack(Items.STRUCTURE_BLOCK)).tip("Baut jede Szene neu, eine Reihe pro Tick"));
        addRenderableWidget(FlatButton.of(cx + bw[0] + bw[1] + 12, y, bw[2], "Zum Spawn", () -> send("tw_back", "")).icon(new ItemStack(Items.RED_BED)).tip("Zurück in die Oberwelt"));
        y = y0() + s(140 + 14);
        KwNetwork.PlayerRow self = data.players().stream().filter(p -> p.name().equals(me())).findFirst().orElse(null);
        bw = three(FlatButton.widthFor(false, "Bypass aus", "Bypass an"), FlatButton.widthFor(false, "Überleben", "Kreativ"), FlatButton.widthFor(false, "Ziele neu laden"));
        addRenderableWidget(FlatButton.of(cx, y, bw[0], self != null && self.bypass() ? "Bypass aus" : "Bypass an", () -> send("bypass", me())).icon(new ItemStack(Items.TRIPWIRE_HOOK)).tip("Mit Bypass ignorieren dich die Stufen-Sperren"));
        addRenderableWidget(FlatButton.of(cx + bw[0] + 6, y, bw[1], self != null && self.creative() ? "Überleben" : "Kreativ", () -> send("mode", me())).icon(new ItemStack(Items.COMMAND_BLOCK)).tip("Wechselt deinen Spielmodus"));
        addRenderableWidget(FlatButton.of(cx + bw[0] + bw[1] + 12, y, bw[2], "Ziele neu laden", () -> send("goals_reload", "")).icon(new ItemStack(Items.WRITABLE_BOOK)).tip("Liest config/kronwerke/goals.json neu ein"));
    }

    /**
     * The widths of three buttons that fill the board's width with six pixels between them:
     * a third each where every word then has room beside its picture, and on a narrow window
     * each as wide as its word needs (given without the picture) with what is left shared out,
     * so no word is cut; the pictures give way first (FlatButton).
     */
    private int[] three(int... need) {
        int third = (cw - 12) / 3;
        if (need[0] + 20 <= third && need[1] + 20 <= third && need[2] + 20 <= third) return new int[] {third, third, cw - 12 - 2 * third};
        int spare = Math.max(0, cw - 12 - need[0] - need[1] - need[2]);
        int a = need[0] + spare / 3, b = need[1] + spare / 3;
        return new int[] {a, b, Math.max(need[2], cw - 12 - a - b)};
    }

    private void initGoals() {
        int y = listTop - scroll;
        int bw = goalButton();
        for (KwNetwork.GoalRow gr : data.goals()) {
            if (visible(y)) {
                int bx = cx + cw - 4 * (bw + 4) + 4 - 6;
                addRenderableWidget(FlatButton.of(bx, y + 3, bw, "Öffnen", () -> send("goal_open", gr.id())).tip("Hebt den Halt vor dem Event auf"));
                addRenderableWidget(FlatButton.confirm(bx + bw + 4, y + 3, bw, "Fertig", "Sicher?", FlatButton.Style.NORMAL, () -> send("goal_complete", gr.id())).tip("Schließt die Stufe sofort ab"));
                addRenderableWidget(FlatButton.confirm(bx + 2 * (bw + 4), y + 3, bw, "Reset", "Sicher?", FlatButton.Style.DANGER, () -> send("goal_reset", gr.id())).tip("Löscht den Fortschritt dieser Stufe"));
                addRenderableWidget(FlatButton.confirm(bx + 3 * (bw + 4), y + 3, bw, "Skalieren", "Anwenden?", FlatButton.Style.NORMAL, () -> send("goal_rescale", gr.id()))
                        .tip("Rechnet die Mengen auf die aktuelle Spielerzahl um", "Erster Klick zeigt alt und neu, zweiter wendet an")
                        .onFirst(() -> send("goal_rescale_preview", gr.id())));
            }
            y += ROW + 6;
        }
        contentH = data.goals().size() * (ROW + 6);
    }

    /** A goal row's four buttons are one width: that of their longest word, the questions they ask on the first click among them. */
    private static int goalButton() {
        return FlatButton.widthFor(false, "Öffnen", "Fertig", "Reset", "Skalieren", "Sicher?", "Anwenden?");
    }

    /** The team list as the field filters it: a name typed there narrows the list. */
    private List<KwNetwork.StreamerView> teamShown() {
        String f = targetText.trim().toLowerCase(java.util.Locale.ROOT);
        if (f.isEmpty()) return data.streamers();
        List<KwNetwork.StreamerView> out = new ArrayList<>();
        for (KwNetwork.StreamerView sv : data.streamers()) {
            if (sv.name().toLowerCase(java.util.Locale.ROOT).contains(f) || sv.invited().stream().anyMatch(n -> n.toLowerCase(java.util.Locale.ROOT).contains(f))) out.add(sv);
        }
        return out;
    }

    private void initTeam() {
        int y = listTop - scroll;
        for (KwNetwork.StreamerView sv : teamShown()) {
            if (visible(y)) {
                if (sv.granted()) {
                    addRenderableWidget(FlatButton.of(cx + cw - 18 - 4 - 18 - 6, y + 3, 18, "-", () -> sendRaw("admin_slots", sv.name() + "|-1")).tip("Ein Platz weniger"));
                    addRenderableWidget(FlatButton.of(cx + cw - 18 - 6, y + 3, 18, "+", () -> sendRaw("admin_slots", sv.name() + "|+1")).tip("Ein Platz mehr"));
                }
            }
            y += ROW;
            for (String p : sv.invited()) {
                if (visible(y)) {
                    addRenderableWidget(FlatButton.confirm(cx + cw - 76 - 4 - 70 - 6, y + 3, 70, "Entfernen", "Sicher?", FlatButton.Style.DANGER, () -> sendRaw("admin_revoke", p)).tip("Nimmt den Spieler von der Whitelist"));
                    addRenderableWidget(FlatButton.of(cx + cw - 76 - 6, y + 3, 76, "Verschieben", () -> sendRaw("admin_move", p + "|" + (target == null ? "" : target.getValue().trim()))).tip("Zu dem Streamer im Feld unten"));
                }
                y += ROW;
            }
        }
        contentH = y + scroll - listTop;
        target = new EditBox(font, cx + 4, bot() - FOOT + 11, 152, 10, Component.literal("Streamer"));
        target.setBordered(false);
        target.setTextColor(Ui.TEXT);
        target.setHint(Component.literal("Name: suchen, Ziel, freischalten").withColor(Works.ON_WOOD_FAINT & 0xFFFFFF));
        target.setValue(targetText);
        target.setMaxLength(16);
        target.setResponder(s -> {
            if (!s.equals(targetText)) {
                targetText = s;
                scroll = 0;
                rebuildWidgets();
            }
        });
        addRenderableWidget(target);
        int fx = cx + 166, fy = bot() - FOOT + 6;
        addRenderableWidget(FlatButton.of(fx, fy, 58, "Streamer", () -> send("grant", targetText.trim() + ";streamer")).tip("Gibt dem Namen im Feld einen Streamer-Platz", "mit den üblichen Plätzen"));
        addRenderableWidget(FlatButton.of(fx + 62, fy, 58, "Season 1", () -> send("grant", targetText.trim() + ";season1")).tip("Platz als Season-1-Spieler, mit 2 Plätzen"));
        addRenderableWidget(FlatButton.of(fx + 124, fy, 30, "+B", () -> send("bonus", targetText.trim() + ";1")).tip("Ein Bonusplatz für den Namen im Feld"));
        addRenderableWidget(FlatButton.confirm(fx + 158, fy, 64, "Entziehen", "Sicher?", FlatButton.Style.DANGER, () -> send("ungrant", targetText.trim()))
                .tip("Nimmt den eigenen Platz weg", "und jeden Platz, den die Person vergeben hat"));
    }

    private void initObelisk() {
        int y = y0() + s(36);
        addRenderableWidget(FlatButton.confirm(cx, y, 150, "Hier bauen", "An meiner Position?", FlatButton.Style.PRIMARY, () -> send("obelisk_here", "")).icon(new ItemStack(Items.AMETHYST_CLUSTER)).tip("Baut den Obelisken an deiner Position", "Ein alter wird vorher abgebaut"));
        addRenderableWidget(FlatButton.of(cx + 156, y, 130, "Abgaben im Chat", () -> send("obelisk_info", "")).icon(new ItemStack(Items.PAPER)).tip("Schreibt Position und Stand in den Chat"));
        y = y0() + s(70 + 36);
        addRenderableWidget(FlatButton.confirm(cx, y, 150, "Rangliste hier", "Wand hier aufstellen?", FlatButton.Style.NORMAL, () -> send("board_here", "")).icon(new ItemStack(Items.CHISELED_DEEPSLATE)).tip("Stellt die Ranglisten-Wand vor dich"));
    }

    private boolean side() {
        return data.server() != null && data.server().side();
    }

    private void initPlayers() {
        int y = listTop - scroll;
        int[] bw = playerButtons();
        int all = 0;
        for (int b : bw) all += b + 4;
        for (KwNetwork.PlayerRow pr : data.players()) {
            if (visible(y)) {
                int bx = cx + cw - all + 4 - 6;
                int[] at = new int[bw.length];
                for (int i = 0, x = bx; i < bw.length; x += bw[i] + 4, i++) at[i] = x;
                addRenderableWidget(FlatButton.confirm(at[4], y + 3, bw[4], "Kick", "Sicher?", FlatButton.Style.DANGER, () -> send("kick", pr.name())).tip("Wirft " + pr.name() + " vom Server"));
                if (!pr.server().isEmpty()) {
                    // on another server: a kick reaches them there, the rest does not
                    y += ROW;
                    continue;
                }
                addRenderableWidget(FlatButton.of(at[0], y + 3, bw[0], "TP", () -> send("tp", pr.name())).tip("Teleportiert dich zu " + pr.name()));
                addRenderableWidget(FlatButton.of(at[1], y + 3, bw[1], pr.bypass() ? "Bypass aus" : "Bypass", () -> send("bypass", pr.name())).tip("Stufen-Sperren für diesen Spieler"));
                addRenderableWidget(FlatButton.of(at[2], y + 3, bw[2], pr.creative() ? "Überleben" : "Kreativ", () -> send("mode", pr.name())).tip("Spielmodus wechseln"));
                addRenderableWidget(FlatButton.of(at[3], y + 3, bw[3], "Spawn", () -> send("spawn", pr.name())).tip("Schickt den Spieler zum Spawn"));
            }
            y += ROW;
        }
        contentH = data.players().size() * ROW;
    }

    /** TP, bypass, mode, spawn, kick: each as wide as its longest word, the kick's question among them. */
    private static int[] playerButtons() {
        return new int[] {Math.max(32, FlatButton.widthFor(false, "TP")), FlatButton.widthFor(false, "Bypass aus", "Bypass"), FlatButton.widthFor(false, "Überleben", "Kreativ"),
                FlatButton.widthFor(false, "Spawn"), FlatButton.widthFor(false, "Kick", "Sicher?")};
    }

    private boolean visible(int y) {
        return y >= listTop && y + ROW <= listBottom;
    }

    // ---- input -----------------------------------------------------------------------------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (tab == 2 && target != null && mx >= cx && mx < cx + cw - 60 && my >= listTop && my < listBottom) {
            // a click on a name picks it for the field below: moving, granting, taking back
            int y = listTop - scroll;
            for (KwNetwork.StreamerView sv : teamShown()) {
                if (my >= y && my < y + ROW) {
                    target.setValue(sv.name());
                    return true;
                }
                y += ROW * (1 + sv.invited().size());
            }
        }
        if (mx >= lx() + 6 && mx < lx() + SIDE && my >= top + HEAD + 6) {
            int i = (int) ((my - top - HEAD - 6) / 26);
            if (i >= 0 && i < TABS.length && i != tab && !side()) {
                tab = i;
                scroll = 0;
                Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.2f));
                rebuildWidgets();
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int max = Math.max(0, contentH - (listBottom - listTop));
        int before = scroll;
        scroll = (int) Math.max(0, Math.min(max, scroll - sy * ROW));
        if (scroll != before) rebuildWidgets();
        return true;
    }

    // ---- drawing -----------------------------------------------------------------------

    @Override
    protected void drawHeaderRight(GuiGraphics g, int x1, int y) {
        if (side()) {
            String here = data.server().network();
            Works.tag(g, font, here, x1 - Works.tagWidth(font, here, true), y, "amber");
            return;
        }
        String chip = data.seasonRunning() ? "Season " + data.seasonNumber() + " läuft" : "Vorbereitung";
        Works.tag(g, font, chip, x1 - Works.tagWidth(font, chip, true), y, data.seasonRunning() ? "green" : "amber");
    }

    @Override
    protected void drawContent(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // the tab rail: enamel signs let into the wood, the open one lit with its lamp on
        Works.recess(g, lx() + 6, top + HEAD + 2, lx() + SIDE, bot() - 6);
        for (int i = 0; i < TABS.length; i++) {
            int ty = top + HEAD + 6 + i * 26;
            boolean hover = in(mouseX, mouseY, lx() + 6, ty, lx() + SIDE, ty + 24);
            boolean sign = i == tab || (hover && !side());
            if (sign) {
                Works.enamel(g, lx() + 9, ty, SIDE - 12, 24, i == tab);
                if (i == tab) Works.lamp(g, "amber", lx() + SIDE - 15, ty + 8);
            }
            g.renderItem(ICONS[i], lx() + 14, ty + 4);
            if (sign) g.drawString(font, TABS[i], lx() + 34, ty + 8, i == tab ? Works.INK : Works.INK2, false);
            else g.drawString(font, TABS[i], lx() + 34, ty + 8, side() ? Works.ON_WOOD_FAINT : Works.ON_WOOD_SOFT, true);
            if (hover && i != tab) hover(side() ? "Nur in der Hauptwelt" : TAB_TIPS[i]);
        }
        switch (tab) {
            case 0 -> drawOverview(g);
            case 1 -> drawGoals(g, mouseX, mouseY);
            case 2 -> drawTeam(g);
            case 3 -> drawObelisk(g);
            case 5 -> drawServer(g);
            default -> drawPlayers(g, mouseX, mouseY);
        }
        Works.brassRule(g, cx, bot() - FOOT, lx() + iw() - 8);
        if (target != null) {
            Works.recess(g, cx, bot() - FOOT + 6, cx + 160, bot() - FOOT + 24);
            if (target.isFocused()) g.fill(cx + 1, bot() - FOOT + 23, cx + 159, bot() - FOOT + 24, Ui.GOLD);
        }
        if (!data.message().getString().isEmpty()) {
            int msgX = tab == 2 ? cx + 166 + 226 : cx;
            int msgW = lx() + iw() - 12 - (tab == 2 ? 24 : REFRESH_W) - 8 - msgX;
            g.drawString(font, Ui.fit(font, data.message(), msgW), msgX, bot() - FOOT + 11, data.error() ? 0xFFff6b6b : 0xFF7fd88a, true);
        }
    }

    private void heading(GuiGraphics g, String title, String sub) {
        if (headH() < 36) {
            // a low window: the heading in one line, its second line beside it where there is room
            int tw = g.drawString(font, Ui.fit(font, Component.literal(title).withStyle(ChatFormatting.BOLD), cw), cx, top + HEAD + 6, Works.ON_WOOD_HEAD, true);
            if (cx + cw - tw - 8 > 60) g.drawString(font, Ui.fit(font, sub, cx + cw - tw - 8), tw + 8, top + HEAD + 6, Works.ON_WOOD_SOFT, true);
            Ui.ornament(g, cx, top + HEAD + 17, cx + cw);
            return;
        }
        g.drawString(font, Ui.fit(font, Component.literal(title).withStyle(ChatFormatting.BOLD), cw), cx, top + HEAD + 8, Works.ON_WOOD_HEAD, true);
        g.drawString(font, Ui.fit(font, sub, cw), cx, top + HEAD + 19, Works.ON_WOOD_SOFT, true);
        Ui.ornament(g, cx, top + HEAD + 31, cx + cw);
    }

    private void section(GuiGraphics g, String title, int y) {
        g.drawString(font, title, cx, y, Works.ON_WOOD_HEAD, true);
        Works.brassRule(g, cx + font.width(title) + 6, y + 4, cx + cw);
    }

    private void wrapped(GuiGraphics g, String text, int x, int y, int width, int colour) {
        for (var line : font.split(Component.literal(text), width)) {
            g.drawString(font, line, x, y, colour, true);
            y += 10;
        }
    }

    private void drawOverview(GuiGraphics g) {
        heading(g, "Übersicht", data.players().size() == 1 ? "1 Spieler online" : data.players().size() + " Spieler online");
        int y = y0();
        section(g, "Season", y);
        wrapped(g, data.seasonRunning()
                ? "Season " + data.seasonNumber() + " läuft. Discord und Website zeigen den Obelisken live."
                : "Vorbereitung: Discord und Website zeigen Work in Progress. Abgaben sind nur ein Test, der Start setzt alles zurück.",
                cx, y + 12, cw, Works.ON_WOOD_SOFT);
        y = y0() + s(80);
        section(g, "Testwelt", y);
        g.drawString(font, Ui.fit(font, data.testWorldBuilt() ? "Gebaut, eine Szene pro Screenshot." : "Noch nicht gebaut, der erste Besuch baut sie.", cw), cx, y + 12, Works.ON_WOOD_SOFT, true);
        y = y0() + s(140);
        section(g, "Für mich", y);
    }

    private void drawGoals(GuiGraphics g, int mouseX, int mouseY) {
        heading(g, "Ziele", "Öffnen, abschließen, zurücksetzen, neu skalieren");
        g.enableScissor(cx, listTop, cx + cw, listBottom);
        int y = listTop - scroll;
        int textW = cw - 4 * (goalButton() + 4) - 10;
        int n = 1;
        for (KwNetwork.GoalRow gr : data.goals()) {
            boolean locked = gr.state().equals("gesperrt");
            int colour = gr.percent() >= 100 ? Ui.GREEN : locked ? Ui.DIM : Ui.GOLD;
            Works.recess(g, cx, y, cx + cw, y + ROW);
            Ui.ring(g, cx + 12, y + ROW / 2, 8, 3, gr.percent(), Works.DARK, colour);
            String num = Integer.toString(n);
            g.drawString(font, num, cx + 12 - font.width(num) / 2 + 1, y + ROW / 2 - 4, Works.ON_WOOD, true);
            g.drawString(font, Ui.fit(font, gr.title(), textW - 28), cx + 26, y + 4, Works.ON_WOOD, true);
            String st = gr.state() + (gr.state().equals("läuft") ? ", " + gr.percent() + " %" : "");
            g.drawString(font, Ui.fit(font, st, textW - 28), cx + 26, y + 14, locked ? Works.ON_WOOD_FAINT : Works.ON_WOOD_SOFT, true);
            if (in(mouseX, mouseY, cx, y, cx + textW, y + ROW)) hover(gr.id());
            y += ROW + 6;
            n++;
        }
        g.disableScissor();
    }

    private void drawTeam(GuiGraphics g) {
        int slots = 0, used = 0;
        for (KwNetwork.StreamerView sv : data.streamers()) {
            slots += sv.total();
            used += sv.used();
        }
        long streamers = data.streamers().stream().filter(v -> v.kind().equals("streamer")).count();
        heading(g, "Team", streamers + " Streamer, " + used + " von " + slots + " Plätzen vergeben");
        g.enableScissor(cx, listTop, cx + cw, listBottom);
        int y = listTop - scroll;
        for (KwNetwork.StreamerView sv : teamShown()) {
            Works.recess(g, cx, y + 1, cx + cw, y + ROW - 1);
            face(g, sv.name(), cx + 4, y + 4, 16);
            String count = sv.used() + " / " + sv.total();
            int countX = cx + cw - 46 - 8 - font.width(count);
            String kind = switch (sv.kind()) {
                case "streamer" -> "";
                case "season1" -> "  (Season 1)";
                case "team" -> "  (Team)";
                default -> "  (ohne eigenen Platz)";
            };
            g.drawString(font, Ui.fit(font, sv.name() + kind, countX - cx - 30), cx + 24, y + 8, sv.granted() ? Ui.PURPLE : Works.ON_WOOD_FAINT, true);
            g.drawString(font, count, countX, y + 8, Works.ON_WOOD, true);
            y += ROW;
            for (String p : sv.invited()) {
                g.fill(cx + 11, y, cx + 12, y + ROW, Works.BRASS[4]);
                face(g, p, cx + 18, y + 4, 16);
                g.drawString(font, Ui.fit(font, p, cw - 180), cx + 38, y + 8, Works.ON_WOOD, true);
                y += ROW;
            }
        }
        if (data.streamers().isEmpty()) g.drawString(font, "Noch niemand mit eigenem Platz. Name unten eintragen, dann Streamer oder Season 1.", cx, listTop + 4, Works.ON_WOOD_SOFT, true);
        g.disableScissor();
    }

    private void drawObelisk(GuiGraphics g) {
        heading(g, "Obelisk", data.obelisk().isEmpty() ? "Noch nicht gesetzt" : "Steht bei " + data.obelisk());
        int y = y0();
        section(g, "Bauen", y);
        wrapped(g, "Setzt den Obelisken mit Sockel, Säulen und Strahl an deine Position. Ein alter Obelisk wird vorher abgebaut.", cx, y + 12, cw, Works.ON_WOOD_SOFT);
        y = y0() + s(70);
        section(g, "Rangliste", y);
        wrapped(g, "Die Wand zeigt die fleißigsten Hände pro Ziel, eingraviert in Stein. Sie entsteht vor dir, in Blickrichtung.", cx, y + 12, cw, Works.ON_WOOD_SOFT);
    }

    private EditBox gateName, limit, seasonNo;

    private void initServer() {
        var s = data.server();
        int y = y0() + s(12);
        addRenderableWidget(FlatButton.of(cx + cw - 172, y - 3, 84, s.gateOn() ? "Sperre aus" : "Sperre an", () -> send(s.gateOn() ? "gate_off" : "gate_on", ""))
                .tip("Die Startsperre: bis zum Start nur Ops und die Liste"));
        addRenderableWidget(FlatButton.of(cx + cw - 84, y - 3, 84, s.beta() ? "Beta aus" : "Beta an", () -> send(s.beta() ? "beta_off" : "beta_on", ""))
                .tip("In der Beta kommen alle mit eigenem Platz durch"));
        gateName = new EditBox(font, cx + 4, y + 30, 120, 10, Component.literal("Name"));
        gateName.setBordered(false);
        gateName.setTextColor(Ui.TEXT);
        gateName.setMaxLength(16);
        gateName.setHint(Component.literal("Name für die Liste").withColor(Works.ON_WOOD_FAINT & 0xFFFFFF));
        addRenderableWidget(gateName);
        addRenderableWidget(FlatButton.of(cx + 134, y + 25, 82, "Auf die Liste", () -> send("gate_allow", gateName.getValue().trim())));
        addRenderableWidget(FlatButton.of(cx + 220, y + 25, 82, "Von der Liste", () -> send("gate_deny", gateName.getValue().trim())));
        y = y0() + s(70);
        limit = new EditBox(font, cx + cw - 120, y + 2, 30, 10, Component.literal("Limit"));
        limit.setBordered(false);
        limit.setTextColor(Ui.TEXT);
        limit.setMaxLength(3);
        limit.setValue(Integer.toString(s.queueLimit()));
        addRenderableWidget(limit);
        addRenderableWidget(FlatButton.of(cx + cw - 84, y - 3, 84, "Limit setzen", () -> send("queue_limit", limit.getValue().trim())).tip("Spieler im Netzwerk, ab dann wird gewartet"));
        y = y0() + s(108);
        int lw = locksButton();
        addRenderableWidget(FlatButton.confirm(cx + cw - lw, y - 3, lw, s.locksOn() ? "Sperren aus" : "Sperren an", "Rezepte neu laden?", FlatButton.Style.NORMAL,
                () -> send(s.locksOn() ? "locks_off" : "locks_on", "")).tip("Maschinen stellen spätere Stufen nicht her", "Umschalten lädt alle Rezepte neu"));
    }

    private static int locksButton() {
        return Math.max(84, FlatButton.widthFor(false, "Sperren aus", "Sperren an", "Rezepte neu laden?"));
    }

    private void drawServer(GuiGraphics g) {
        var s = data.server();
        heading(g, "Server", "Was sonst nur Befehle können");
        int y = y0();
        section(g, "Startsperre", y);
        g.drawString(font, Ui.fit(font, (s.gateOn() ? "An" : "Aus") + (s.beta() ? ", Beta" : "") + ". Liste: " + (s.gateList().isEmpty() ? "leer" : s.gateList()), cw - 180),
                cx, y + 12, Works.ON_WOOD_SOFT, true);
        int fy = y0() + s(12) + 30;
        Works.recess(g, cx, fy - 5, cx + 128, fy + 13);
        y = y0() + s(58);
        section(g, "Warteschlange", y);
        g.drawString(font, Ui.fit(font, s.queue(), cw - 130), cx, y + 14, Works.ON_WOOD_SOFT, true);
        Works.recess(g, cx + cw - 124, y + 9, cx + cw - 90, y + 27);
        y = y0() + s(96);
        section(g, "Maschinensperren", y);
        g.drawString(font, Ui.fit(font, s.locks(), cw - locksButton() - 16), cx, y + 14, Works.ON_WOOD_SOFT, true);
        y = y0() + s(134);
        section(g, "Skalierung und Netzwerk", y);
        g.drawString(font, Ui.fit(font, s.scaling(), cw), cx, y + 12, Works.ON_WOOD_SOFT, true);
        g.drawString(font, Ui.fit(font, "Server: " + s.network(), cw), cx, y + 24, Works.ON_WOOD_SOFT, true);
    }

    private void drawPlayers(GuiGraphics g, int mouseX, int mouseY) {
        heading(g, "Spieler", data.players().size() + " online");
        g.enableScissor(cx, listTop, cx + cw, listBottom);
        int y = listTop - scroll;
        int textW = cw - 6;
        for (int b : playerButtons()) textW -= b + 4;
        for (KwNetwork.PlayerRow pr : data.players()) {
            Works.recess(g, cx, y + 1, cx + cw, y + ROW - 1);
            face(g, pr.name(), cx + 4, y + 4, 16);
            g.drawString(font, Ui.fit(font, pr.name(), textW - 26), cx + 24, y + 4, Works.ON_WOOD, true);
            List<String> tags = new ArrayList<>();
            tags.add(pr.server().isEmpty() ? pr.where() : "auf " + pr.server());
            if (!pr.place().isEmpty()) tags.add(pr.place());
            if (pr.bypass()) tags.add("Bypass");
            if (pr.creative()) tags.add("Kreativ");
            g.drawString(font, Ui.fit(font, String.join(", ", tags), textW - 26), cx + 24, y + 13, Works.ON_WOOD_SOFT, true);
            y += ROW;
        }
        if (data.players().isEmpty()) g.drawString(font, "Niemand online.", cx, listTop + 4, Works.ON_WOOD_SOFT, true);
        g.disableScissor();
    }

    /** The face of a player when the client knows the skin (online players), a frame otherwise. */
    private void face(GuiGraphics g, String name, int x, int y, int size) {
        var conn = Minecraft.getInstance().getConnection();
        PlayerInfo info = conn == null ? null : conn.getPlayerInfo(name);
        if (info != null) {
            PlayerFaceRenderer.draw(g, info.getSkin(), x, y, size);
        } else {
            g.fill(x, y, x + size, y + size, Works.DARK);
            g.fill(x + 1, y + 1, x + size - 1, y + size - 1, Works.WOOD[4]);
        }
    }
}
