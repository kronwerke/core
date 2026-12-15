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
 * The hunt's book, in the journal's binding (JournalBook): on the left page where the player
 * is (the train, the station), who the partner is, the people met so far; on the right
 * the station (the piece of the riddle only this player sees, the hint, the answer, what the
 * last station's solution was). In the finale the left page leads to the treasure and the
 * right one holds the player's last piece. It shows what the server last said and is drawn
 * anew from it every frame.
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
        left(g);
        right(g, mx, my, partial);
        boolean closeHover = book.overClose(mx, my);
        book.drawTop(g, closeHover);
        if (closeHover) g.renderComponentTooltip(font, List.of(Text.t("ui.close", "Schließen (Esc)")), mx, my);
    }

    // ---- the pages ----

    private int wrap(GuiGraphics g, String s, int x, int y, int w, int colour) {
        for (FormattedCharSequence line : font.split(Component.literal(s), w)) {
            g.drawString(font, line, x, y, colour, false);
            y += 10;
        }
        return y;
    }

    private int heading(GuiGraphics g, String s, int x, int y, int right, int colour) {
        g.drawString(font, Ui.fit(font, Component.literal(s).withStyle(ChatFormatting.BOLD), right - x), x, y, colour, false);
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

    private void left(GuiGraphics g) {
        int[] r = book.left();
        int x = r[0] + 10, right = r[2] - 12, y = r[1] + 10;
        String state = ClientHunt.str("state");
        y = heading(g, ClientHunt.str("title"), x, y, right, JournalPages.INK_RED);
        JournalPages.flourish(g, x, y, right);
        y += 10;
        leftArea = new int[] {x, y, right, r[3] - 6};
        int w = right - x;
        int h = column(g, x, y, right, r[3] - 6, leftScroll, yy -> {
            boolean finale = state.equals("finale") || state.equals("delivered");
            if (ClientHunt.bool("open")) {
                yy = wrap(g, tr("event.book.open", "Der Schatz ist offen!"), x, yy, w, JournalPages.INK_GREEN) + 2;
                yy = wrap(g, ClientHunt.str("sentence"), x, yy, w, JournalPages.INK) + 4;
                yy = wrap(g, ClientHunt.str("opened"), x, yy, w, JournalPages.INK2) + 6;
            } else {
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
                yy = wrap(g, t, x, yy, w, JournalPages.INK2) + 6;
            }
            List<String> partners = ClientHunt.list("partners");
            if (!partners.isEmpty() && !finale) {
                yy = wrap(g, partners.size() > 1 ? tr("event.book.partners", "Deine Partner") : tr("event.book.partner", "Dein Partner"), x, yy, w, JournalPages.INK_FADE) + 2;
                List<String> there = ClientHunt.list("there");
                for (String p : partners) {
                    Heads.face(g, p, x, yy, 10, JournalBook.PAPER[3]);
                    String mark = there.contains(p) ? tr("event.book.there", "ist da") : "";
                    int mw = mark.isEmpty() ? 0 : font.width(mark) + 4;
                    g.drawString(font, Ui.fit(font, p, w - 14 - mw), x + 14, yy + 1, JournalPages.INK_BLUE, false);
                    if (!mark.isEmpty()) g.drawString(font, mark, right - font.width(mark), yy + 1, JournalPages.INK_GREEN, false);
                    yy += 13;
                }
                if (!ClientHunt.str("station").isEmpty()) yy = wrap(g, tr("event.book.station", "Station: %s", ClientHunt.str("station")), x, yy + 2, w, JournalPages.INK2);
                yy += 4;
            }
            List<String> met = ClientHunt.list("met");
            JournalPages.flourish(g, x, yy + 2, right);
            yy = wrap(g, tr("event.book.contacts", "Kontakte: %s", met.size()), x, yy + 10, w, JournalPages.INK_RED);
            if (!met.isEmpty()) yy = wrap(g, String.join(", ", met), x, yy + 1, w, JournalPages.INK2);
            return yy;
        });
        leftMax = Math.max(0, h - (r[3] - 6 - y));
        leftScroll = Math.min(leftScroll, leftMax);
    }

    private void right(GuiGraphics g, int mx, int my, float partial) {
        int[] r = book.right();
        int x = r[0] + 14, right = r[2] - 9, y = r[1] + 10;
        int w = right - x;
        String state = ClientHunt.str("state");
        send = null;
        hint = null;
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
            long sol = ClientHunt.left("solution_in");
            if (sol > 0) {
                String t = Ui.fit(font, tr("event.book.solution_in", "Die Lösung kommt in %s.", ClientHunt.clock(sol)), w);
                g.drawString(font, t, x, foot - 9, JournalPages.INK_FADE, false);
                foot -= 12;
            }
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
                yy = wrap(g, piece, x, yy, w, JournalPages.INK) + 4;
                yy = wrap(g, tr("event.book.only_you", "Nur du siehst das. Erzählt euch, was ihr habt."), x, yy, w, JournalPages.INK_FADE) + 4;
                for (String tip : ClientHunt.list("hints")) yy = wrap(g, tr("event.book.hint", "Tipp: %s", tip), x, yy, w, JournalPages.INK_GREEN) + 4;
                if (ClientHunt.bool("hint_ready")) {
                    int[] at = plate(g, Ui.fit(font, tr("event.book.hint_button", "Tipp zeigen"), w - 16), x, yy, mx, my, false);
                    // clickable only where it can be seen
                    if (at[1] >= top && at[3] <= bottom) hint = at;
                    yy += 22;
                } else if (ClientHunt.left("hint_in") > 0) {
                    yy = wrap(g, tr("event.book.hint_in", "Ein Tipp kommt in %s.", ClientHunt.clock(ClientHunt.left("hint_in"))), x, yy, w, JournalPages.INK_FADE) + 4;
                }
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
