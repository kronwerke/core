package de.kronwerke.core.client.village;

import java.util.List;

import org.lwjgl.glfw.GLFW;

import de.kronwerke.core.Text;
import de.kronwerke.core.client.ui.Heads;
import de.kronwerke.core.client.ui.Ui;
import de.kronwerke.core.event.EventNet;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The hunt's book, in the journal's binding (JournalBook). Left page: where the player is, and
 * at a station its name, what to do and how much of it is done, the partner, the hints and the
 * people met so far. Right page: the piece of the riddle only this player sees, set like a page
 * of a notebook (the place on a marked strip, numbered steps, boxes to tick; what is done is
 * ticked and struck through), and at its foot the answer or the button that looks at the box.
 * In the finale the left page leads to the treasure and the right one holds the player's last
 * piece. It shows what the server last said and is drawn anew from it every frame.
 */
public final class HuntBook extends Screen {
    private JournalBook book;
    private EditBox answer;
    private int[] send, hint, go, leftArea, rightArea;
    private boolean goSkip;
    private int leftScroll, rightScroll, leftMax, rightMax;

    public HuntBook() {
        super(Component.translatableWithFallback("kronwerke.event.book", "Jagdbuch"));
    }

    private static String tr(String key, String fallback, Object... args) {
        return Text.t(key, fallback, args).getString();
    }

    @Override
    protected void init() {
        book = JournalBook.of(width, height);
        int[] r = book.right();
        String before = answer == null ? "" : answer.getValue();
        answer = new EditBox(font, r[0] + 14, r[3] - 34, r[2] - r[0] - 14 - 70, 14, Component.literal(""));
        answer.setMaxLength(60);
        answer.setTextShadow(false);
        answer.setValue(before);
        answer.setHint(Component.literal(tr("event.book.answer_hint", "Eure Antwort")).withStyle(ChatFormatting.DARK_GRAY));
        addWidget(answer);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderTransparentBackground(g);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        if (!ClientHunt.active()) {
            onClose();
            return;
        }
        renderBackground(g, mx, my, partial);
        book.drawBase(g, List.of(), "", -1);
        left(g, mx, my);
        right(g, mx, my, partial);
        boolean closeHover = book.overClose(mx, my);
        book.drawTop(g, closeHover);
        if (closeHover) g.renderComponentTooltip(font, List.of(Text.t("ui.close", "Schließen (Esc)")), mx, my);
    }

    // ---- the pages ----

    private int wrap(GuiGraphics g, String s, int x, int y, int w, int colour) {
        return wrap(g, Component.literal(s), x, y, w, colour);
    }

    private int wrap(GuiGraphics g, Component s, int x, int y, int w, int colour) {
        for (FormattedCharSequence line : font.split(s, w)) {
            g.drawString(font, line, x, y, colour, false);
            y += 10;
        }
        return y;
    }

    private int heading(GuiGraphics g, String s, int x, int y, int right, int colour) {
        // a long name is written thinner rather than cut
        Component c = Component.literal(s).withStyle(ChatFormatting.BOLD);
        if (font.width(c) > right - x) c = Component.literal(s);
        g.drawString(font, Ui.fit(font, c, right - x), x, y, colour, false);
        return y + 12;
    }

    /**
     * The writing of one page below its heading: drawn from y0 down, shifted by how far the page
     * is scrolled and cut at its foot, so a long riddle or a long list never runs over the edge
     * of the page at any size of the window. Returns how high the writing is.
     */
    private interface Writing {
        int draw(int y);
    }

    private int column(GuiGraphics g, int x0, int y0, int x1, int y1, int scroll, Writing w) {
        g.enableScissor(x0, y0, x1, y1);
        int end = w.draw(y0 - scroll);
        g.disableScissor();
        int height = end + scroll - y0;
        if (height > y1 - y0) {
            // a pencilled mark at the page's edge: there is more, the wheel shows it
            int track = y1 - y0, thumb = Math.max(8, track * track / height);
            int top = y0 + (track - thumb) * Math.min(scroll, height - track) / Math.max(1, height - track);
            for (int y = y0; y < y1; y += 2) g.fill(x1 + 2, y, x1 + 3, y + 1, JournalBook.PAPER[4]);
            g.fill(x1 + 1, top, x1 + 4, top + thumb, JournalPages.INK2);
        }
        return height;
    }

    private void left(GuiGraphics g, int mx, int my) {
        int[] r = book.left();
        int x = r[0] + 10, right = r[2] - 12, y = r[1] + 10;
        String state = ClientHunt.str("state");
        boolean at = state.equals("together") && !ClientHunt.bool("open") && !ClientHunt.str("piece").isEmpty();
        y = heading(g, at && !ClientHunt.str("station").isEmpty() ? ClientHunt.str("station") : ClientHunt.str("title"), x, y, right, JournalPages.INK_RED);
        JournalPages.flourish(g, x, y, right);
        y += 10;
        hint = null;
        int top = y, bottom = r[3] - 6;
        leftArea = new int[] {x, top, right, bottom};
        int w = right - x;
        int h = column(g, x, top, right, bottom, leftScroll, yy -> {
            yy = at ? atStation(g, x, yy, right, top, bottom, mx, my) : onTheWay(g, x, yy, w, state);
            boolean finale = state.equals("finale") || state.equals("delivered");
            List<String> partners = ClientHunt.list("partners");
            if (!partners.isEmpty() && !finale && !at) {
                yy = partners(g, partners, x, yy, right);
                if (!ClientHunt.str("station").isEmpty()) yy = wrap(g, tr("event.book.station", "Station: %s", ClientHunt.str("station")), x, yy + 2, w, JournalPages.INK2);
                yy += 4;
            }
            return met(g, x, yy, right);
        });
        leftMax = Math.max(0, h - (bottom - top));
        leftScroll = Math.min(leftScroll, leftMax);
    }

    private int onTheWay(GuiGraphics g, int x, int y, int w, String state) {
        if (ClientHunt.bool("open")) {
            y = wrap(g, tr("event.book.open", "Der Schatz ist offen!"), x, y, w, JournalPages.INK_GREEN) + 2;
            y = wrap(g, ClientHunt.str("sentence"), x, y, w, JournalPages.INK) + 4;
            return wrap(g, ClientHunt.str("opened"), x, y, w, JournalPages.INK2) + 6;
        }
        String t = switch (ClientHunt.str("phase").equals("arrive") ? "arrive" : state) {
            case "board" -> tr("event.book.board", "Dein Zug wartet mit offener Tür. Steig ein, er fährt los, sobald ihr alle drin seid.");
            case "ride" -> ClientHunt.str("phase").equals("finale") ? tr("event.book.ride_finale", "Du sitzt im Zug zur Lobby. Dort bringst du dein Stück zum Schatz.")
                    : ClientHunt.list("partners").isEmpty() ? tr("event.book.ride_looking", "Du sitzt im Zug. Sobald jemand frei ist, bekommst du einen Partner, wenn es geht jemanden, den du noch nicht kennst.")
                    : tr("event.book.ride", "Du sitzt mit deinem Partner im Zug. Er bringt euch zu eurer Station, dort steigt ihr aus.");
            case "wait" -> tr("event.book.wait", "Du bist angekommen. Die Tür geht auf, sobald dein Partner da ist.");
            case "together" -> tr("event.book.together", "Ihr seid an der Station. Jeder sieht nur seinen Teil des Rätsels: erzählt euch, was ihr habt.");
            case "finale", "delivered" -> tr("event.book.finale", "Alle Züge fahren zur Lobby. Bring dein Stück zum Schatz.");
            default -> tr("event.book.arrive", "Gleich geht es los. Du bekommst einen Partner, den du noch nicht kennst, und ihr fahrt mit dem Zug zu eurer Station.");
        };
        return wrap(g, t, x, y, w, JournalPages.INK2) + 6;
    }

    /** At a station: what to do and how much of it is done, who is there, the hints. */
    private int atStation(GuiGraphics g, int x, int y, int right, int top, int bottom, int mx, int my) {
        int w = right - x;
        String goal = ClientHunt.str("goal");
        if (!goal.isEmpty()) y = wrap(g, goal, x, y, w, JournalPages.INK) + 2;
        long of = ClientHunt.num("right_of");
        if (of > 0) {
            long n = Math.max(0, ClientHunt.num("right"));
            String count = tr("event.book.count", "%s von %s", n, of);
            int cw = font.width(count);
            JournalPages.bar(g, x, y + 1, right - cw - 6, (double) n / of, n >= of);
            g.drawString(font, count, right - cw, y, n >= of ? JournalPages.INK_GREEN : JournalPages.INK_BLUE, false);
            y += 12;
        }
        y = partners(g, ClientHunt.list("partners"), x, y + 4, right) + 2;
        y = wrap(g, tr("event.book.only_you", "Nur du siehst deinen Teil. Erzählt euch, was ihr habt."), x, y, w, JournalPages.INK2) + 5;
        // the hints on a slip of their own colour, so they are found again at a glance
        for (String tip : ClientHunt.list("hints")) {
            List<FormattedCharSequence> lines = font.split(Component.literal(tip), w - 20);
            int h = lines.size() * 10 + 6;
            slip(g, x, y, w, h);
            g.blitSprite(JournalBook.sprite("ink_star_red"), x + 5, y + 3, 9, 9);
            int ty = y + 4;
            for (FormattedCharSequence l : lines) {
                g.drawString(font, l, x + 17, ty, JournalPages.INK, false);
                ty += 10;
            }
            y += h + 3;
        }
        if (ClientHunt.bool("hint_ready")) {
            int[] at = plate(g, Ui.fit(font, tr("event.book.hint_button", "Tipp zeigen"), w - 16), x, y, mx, my, false);
            // clickable only where it can be seen
            if (at[1] >= top && at[3] <= bottom) hint = at;
            y += 22;
        } else if (ClientHunt.left("hint_in") > 0) {
            y = wrap(g, tr("event.book.hint_in", "Ein Tipp kommt in %s.", ClientHunt.clock(ClientHunt.left("hint_in"))), x, y, w, JournalPages.INK_FADE);
        }
        long sol = ClientHunt.left("solution_in");
        if (sol > 0) y = wrap(g, tr("event.book.solution_in", "Die Lösung kommt in %s.", ClientHunt.clock(sol)), x, y, w, JournalPages.INK_FADE);
        return y + 4;
    }

    private int partners(GuiGraphics g, List<String> partners, int x, int y, int right) {
        if (partners.isEmpty()) return y;
        y = wrap(g, partners.size() > 1 ? tr("event.book.partners", "Deine Partner") : tr("event.book.partner", "Dein Partner"), x, y, right - x, JournalPages.INK_FADE) + 2;
        List<String> there = ClientHunt.list("there");
        for (String p : partners) {
            g.blitSprite(JournalBook.sprite("slot"), x, y, 18, 18);
            Heads.face(g, p, x + 2, y + 2, 14, JournalBook.PAPER[3]);
            String mark = there.contains(p) ? tr("event.book.there", "ist da") : "";
            int mw = mark.isEmpty() ? 0 : font.width(mark) + 14;
            g.drawString(font, Ui.fit(font, p, right - x - 24 - mw), x + 23, y + 5, JournalPages.INK_BLUE, false);
            if (!mark.isEmpty()) {
                g.blitSprite(JournalBook.sprite("ink_tick_green"), right - mw + 2, y + 4, 9, 9);
                g.drawString(font, mark, right - mw + 14, y + 5, JournalPages.INK_GREEN, false);
            }
            y += 21;
        }
        return y;
    }

    /** Who was met so far: their faces side by side, the newest last. */
    private int met(GuiGraphics g, int x, int y, int right) {
        List<String> met = ClientHunt.list("met");
        JournalPages.flourish(g, x, y + 2, right);
        y = wrap(g, tr("event.book.contacts", "Kontakte: %s", met.size()), x, y + 11, right - x, JournalPages.INK_RED) + 2;
        int fx = x;
        for (String p : met) {
            if (fx + 12 > right) {
                fx = x;
                y += 15;
            }
            Heads.face(g, p, fx, y, 12, JournalBook.PAPER[3]);
            fx += 15;
        }
        return met.isEmpty() ? y : y + 15;
    }

    // ---- the piece of the riddle, set like a page of a notebook ----

    private static final java.util.regex.Pattern STEP = java.util.regex.Pattern.compile("(\\d{1,2})\\. (.*)");

    private int piece(GuiGraphics g, String piece, int x, int y, int right) {
        List<String> tasks = ClientHunt.list("tasks"), done = ClientHunt.list("done");
        int w = right - x, indent = 0;
        boolean first = true;
        for (String line : piece.split("\n")) {
            String s = line.strip();
            if (s.isEmpty()) {
                y += 4;
                indent = 0;
                continue;
            }
            int colon = s.indexOf(": ");
            if (first && colon > 0 && (s.startsWith("Ort: ") || s.startsWith("Place: "))) {
                // where to go, on a strip of its own
                List<FormattedCharSequence> lines = font.split(Component.literal(upper(s.substring(colon + 2))), w - 20);
                int h = lines.size() * 10 + 5;
                slip(g, x, y, w, h);
                g.blitSprite(JournalBook.sprite("ink_flag"), x + 6, y + 3, 9, 9);
                int ty = y + 3;
                for (FormattedCharSequence l : lines) {
                    g.drawString(font, l, x + 18, ty, JournalPages.INK_BLUE, false);
                    ty += 10;
                }
                y += h + 5;
                first = false;
                continue;
            }
            first = false;
            var step = STEP.matcher(s);
            if (step.matches()) {
                g.drawString(font, Component.literal(step.group(1)).withStyle(ChatFormatting.BOLD), x + 1, y, JournalPages.INK_RED, false);
                y = wrap(g, step.group(2), x + 12, y, w - 12, JournalPages.INK) + 3;
                indent = 12;
            } else if (s.startsWith("- ")) {
                String t = s.substring(2);
                int ix = x + indent;
                if (tasks.contains(t)) {
                    boolean ok = done.contains(t);
                    g.blitSprite(JournalBook.sprite(ok ? "box_done" : "box_open"), ix, y - 1, 10, 9);
                    y = wrap(g, Component.literal(t).withStyle(st -> st.withStrikethrough(ok)), ix + 14, y, right - ix - 14, ok ? JournalPages.INK_FADE : JournalPages.INK) + 3;
                } else {
                    g.fill(ix + 2, y + 3, ix + 4, y + 5, JournalPages.INK_RED);
                    // "Kerzen: jede brennende Flamme": what it is about in its own ink
                    int c = t.indexOf(": ");
                    Component text = c > 0 && c <= 50 ? Component.literal(t.substring(0, c + 1)).withColor(JournalPages.INK_BLUE & 0xFFFFFF)
                            .append(Component.literal(t.substring(c + 1)).withColor(JournalPages.INK & 0xFFFFFF)) : Component.literal(t);
                    y = wrap(g, text, ix + 8, y, right - ix - 8, JournalPages.INK) + 1;
                }
            } else {
                indent = 0;
                // "4 Drähte:" stands over its list
                boolean over = s.endsWith(":") && s.length() <= 24;
                y = wrap(g, over ? Component.literal(s).withStyle(ChatFormatting.BOLD) : Component.literal(s), x, y, w, over ? JournalPages.INK2 : JournalPages.INK) + (over ? 1 : 3);
            }
        }
        return y;
    }

    /** A strip of yellowed paper with a red edge, as the journal marks the chosen quest, at any height. */
    private static void slip(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x + 1, y + 1, x + w + 1, y + h + 1, 0x30987a4e);
        g.fill(x, y, x + w, y + h, 0xFFf3dfa4);
        g.fill(x, y, x + 2, y + h, JournalPages.INK_RED);
    }

    private static String upper(String s) {
        return s.isEmpty() ? s : s.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + s.substring(1);
    }

    private void right(GuiGraphics g, int mx, int my, float partial) {
        int[] r = book.right();
        int x = r[0] + 14, right = r[2] - 9, y = r[1] + 10;
        int w = right - x;
        String state = ClientHunt.str("state");
        send = null;
        go = null;
        answer.visible = false;
        boolean finale = state.equals("finale") || state.equals("delivered") || ClientHunt.bool("open");
        String piece = ClientHunt.str("piece");
        boolean together = !finale && state.equals("together") && !piece.isEmpty();
        // the answer field only for a riddle answered in the book; the others are solved in the box
        boolean station = together && ClientHunt.str("puzzle").equals("answer");
        y = heading(g, finale ? tr("event.book.last_piece", "Dein letztes Stück") : tr("event.book.your_piece", "Dein Teil des Rätsels"), x, y, right, JournalPages.INK_RED);
        JournalPages.flourish(g, x, y, right);
        y += 10;
        // the foot of the page stays where it is: the answer, and when the solution comes
        int foot = r[3] - 6;
        if (station) {
            String label = tr("event.book.send", "Antworten");
            int bw = font.width(label) + 16;
            answer.setX(x);
            answer.setY(foot - 15);
            answer.setWidth(Math.max(30, w - bw - 6));
            answer.visible = true;
            g.fill(answer.getX() - 2, answer.getY() + answer.getHeight(), answer.getX() + answer.getWidth(), answer.getY() + answer.getHeight() + 1, JournalPages.INK2);
            answer.setTextColor(0xFF33231a);
            answer.setBordered(false);
            answer.render(g, mx, my, partial);
            send = plate(g, label, right - bw, answer.getY() - 4, mx, my, true);
            foot = answer.getY() - 8;
        }
        // the way out is always in sight: "Prüfen" looks at the box at once, later "Weiterfahren" goes on without the solution
        goSkip = together && ClientHunt.left("skip_in") == 0;
        if (together && (goSkip || !station)) {
            String label = goSkip ? ClientHunt.bool("skip_wish") ? tr("event.book.skip_wait", "Wartet auf deinen Partner") : tr("event.book.skip", "Weiterfahren") : tr("event.book.done", "Prüfen");
            go = plate(g, Ui.fit(font, label, w - 16), x, foot - 19, mx, my, true);
            foot -= 24;
        }
        int top = y, bottom = foot;
        rightArea = new int[] {x, top, right, bottom};
        int h = column(g, x, top, right, bottom, rightScroll, yy -> {
            if (finale) {
                String word = ClientHunt.str("word");
                if (!word.isEmpty()) yy = wrap(g, word, x, yy, w, JournalPages.INK_BLUE) + 6;
                if (!ClientHunt.bool("open")) {
                    String t = state.equals("delivered") ? tr("event.book.delivered", "Dein Stück liegt beim Schatz. Es fehlen noch %s.", ClientHunt.num("missing"))
                            : tr("event.book.bring", "Bring es zum Schatz. Er öffnet sich erst, wenn alle ihr Stück gebracht haben. Es fehlen noch %s.", ClientHunt.num("missing"));
                    yy = wrap(g, t, x, yy, w, JournalPages.INK2);
                    String where = ClientHunt.str("where");
                    if (!where.isEmpty() && !state.equals("delivered")) yy = wrap(g, where, x, yy + 4, w, JournalPages.INK2);
                }
                return yy;
            }
            if (together) {
                String item = ClientHunt.str("piece_item");
                if (!item.isEmpty()) {
                    g.blitSprite(JournalBook.sprite("slot"), x, yy, 18, 18);
                    g.renderItem(Ui.icon(item), x + 1, yy + 1);
                    yy = Math.max(yy + 20, wrap(g, tr("event.book.item", "Das hast du dafür bekommen."), x + 22, yy + 5, w - 22, JournalPages.INK_FADE) + 4);
                }
                yy = piece(g, piece, x, yy, right);
                String wrong = ClientHunt.str("wrong");
                if (!wrong.isEmpty()) yy = wrap(g, tr("event.book.wrong", "Zuletzt geraten: %s. Leider nicht.", wrong), x, yy, w, JournalPages.INK_RED);
                return yy;
            }
            String t = switch (state) {
                case "board", "ride" -> tr("event.book.on_way", "Wenn ihr beide an der Station seid, steht hier dein Teil des Rätsels. Dein Partner hat den anderen.");
                case "wait" -> tr("event.book.waiting", "Du bist da! Sobald dein Partner ankommt, steht hier dein Teil des Rätsels.");
                default -> ClientHunt.str("phase").equals("arrive") ? tr("event.book.rules", "So geht es: An jeder Station trefft ihr euch zu zweit. Jeder sieht nur seinen Teil des Rätsels, also erzählt euch, was ihr habt. Gelöst, geht die Tür zum Zug auf, und jeder fährt zu jemand Neuem. Am Ende bringt jeder sein letztes Stück zum Schatz.") : "";
            };
            if (!t.isEmpty()) yy = wrap(g, t, x, yy, w, JournalPages.INK2) + 8;
            String last = ClientHunt.str("last");
            if (!last.isEmpty()) {
                JournalPages.flourish(g, x, yy, right);
                yy += 10;
                String kind = ClientHunt.str("last_kind");
                yy = wrap(g, kind.equals("solution") ? tr("event.book.last_solution", "Die letzte Lösung war: %s", last) : tr("event.book.last_solved", "Zuletzt gelöst: %s", last), x, yy,
                        w, JournalPages.INK2);
            }
            return yy;
        });
        rightMax = Math.max(0, h - (bottom - top));
        rightScroll = Math.min(rightScroll, rightMax);
    }

    /** A brass plate with a word on it; returns where it lies, to be clicked. */
    private int[] plate(GuiGraphics g, String label, int x, int y, int mx, int my, boolean main) {
        int bw = font.width(label) + 16;
        boolean hover = mx >= x && mx < x + bw && my >= y && my < y + 18;
        g.blitSprite(JournalBook.sprite((main ? "plate_main" : "plate") + (hover ? "_hover" : "")), x, y, bw, 18);
        g.drawString(font, label, x + 8, y + 5, hover ? JournalPages.BRASS_LIGHT : JournalPages.CREAM, true);
        return new int[] {x, y, x + bw, y + 18};
    }

    // ---- the mouse and the keys ----

    private static boolean in(int[] a, double x, double y) {
        return a != null && x >= a[0] && x < a[2] && y >= a[1] && y < a[3];
    }

    private void submit() {
        String text = answer.getValue().strip();
        if (text.isEmpty()) return;
        PacketDistributor.sendToServer(new EventNet.Act(EventNet.Act.ANSWER, text));
        answer.setValue("");
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1f));
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0 && book.overClose((int) mx, (int) my)) {
            onClose();
            return true;
        }
        if (button == 0 && in(send, mx, my)) {
            submit();
            return true;
        }
        if (button == 0 && in(go, mx, my)) {
            PacketDistributor.sendToServer(new EventNet.Act(goSkip ? EventNet.Act.SKIP : EventNet.Act.CHECK, ""));
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
            return true;
        }
        if (button == 0 && in(hint, mx, my)) {
            PacketDistributor.sendToServer(new EventNet.Act(EventNet.Act.HINT, ""));
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (in(leftArea, mx, my)) leftScroll = Math.max(0, Math.min(leftMax, leftScroll - (int) Math.round(dy * 12)));
        else if (in(rightArea, mx, my)) rightScroll = Math.max(0, Math.min(rightMax, rightScroll - (int) Math.round(dy * 12)));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (answer.visible && answer.isFocused() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            submit();
            return true;
        }
        if (!answer.isFocused() && ClientVillage.JOURNAL.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
