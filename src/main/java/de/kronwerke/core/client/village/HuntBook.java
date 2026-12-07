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
 * The hunt's book, in the journal's binding (JournalBook): on the left page the trail (the
 * riddle that leads to the station, who the partner is, the people met so far), on the right
 * the station (the piece of the riddle only this player sees, the hint, the answer, what the
 * last station's solution was). In the finale the left page leads to the treasure and the
 * right one holds the player's last piece. It shows what the server last said and is drawn
 * anew from it every frame.
 */
public final class HuntBook extends Screen {
    private JournalBook book;
    private EditBox answer;
    private int[] send, hint;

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

    private void left(GuiGraphics g) {
        int[] r = book.left();
        int x = r[0] + 10, right = r[2] - 12, y = r[1] + 10;
        String state = ClientHunt.str("state");
        y = heading(g, ClientHunt.str("title"), x, y, right, JournalPages.INK_RED);
        JournalPages.flourish(g, x, y, right);
        y += 10;
        boolean finale = state.equals("finale") || state.equals("delivered");
        String clue = ClientHunt.str("clue");
        if (ClientHunt.bool("open")) {
            g.drawString(font, tr("event.book.open", "Der Schatz ist offen!"), x, y, JournalPages.INK_GREEN, false);
            y = wrap(g, ClientHunt.str("sentence"), x, y + 12, right - x, JournalPages.INK) + 4;
            y = wrap(g, ClientHunt.str("opened"), x, y, right - x, JournalPages.INK2) + 6;
        } else if (!clue.isEmpty()) {
            g.drawString(font, finale ? tr("event.book.to_treasure", "Der Weg zum Schatz") : tr("event.book.trail", "Deine Spur"), x, y, JournalPages.INK_FADE, false);
            y = wrap(g, clue, x, y + 12, right - x, JournalPages.INK) + 6;
        } else {
            String s = switch (ClientHunt.str("phase").equals("arrive") ? "arrive" : state) {
                case "solo" -> tr("event.book.solo", "Gerade ist niemand frei. Ganz in der Nähe liegt etwas versteckt: oben rechts siehst du, ob es warm oder kalt ist.");
                case "free" -> tr("event.book.free", "Ich suche dir gerade einen Partner. Gleich bekommst du deine Spur.");
                default -> tr("event.book.arrive", "Gleich geht es los. Du bekommst eine Spur und einen Partner, den du noch nicht kennst.");
            };
            y = wrap(g, s, x, y, right - x, JournalPages.INK2) + 6;
        }
        List<String> partners = ClientHunt.list("partners");
        if (!partners.isEmpty() && !finale) {
            g.drawString(font, partners.size() > 1 ? tr("event.book.partners", "Deine Partner") : tr("event.book.partner", "Dein Partner"), x, y, JournalPages.INK_FADE, false);
            y += 12;
            List<String> there = ClientHunt.list("there");
            for (String p : partners) {
                Heads.face(g, p, x, y, 10, JournalBook.PAPER[3]);
                g.drawString(font, p, x + 14, y + 1, JournalPages.INK_BLUE, false);
                if (there.contains(p)) {
                    String w = tr("event.book.there", "ist da");
                    g.drawString(font, w, right - font.width(w), y + 1, JournalPages.INK_GREEN, false);
                }
                y += 13;
            }
            if (!ClientHunt.str("station").isEmpty()) {
                y += 2;
                y = wrap(g, tr("event.book.station", "Station: %s", ClientHunt.str("station")), x, y, right - x, JournalPages.INK2);
            }
            y += 4;
        }
        // the people met, at the foot of the page
        List<String> met = ClientHunt.list("met");
        int foot = r[3] - 14 - Math.min(4, Math.max(1, (met.size() + 2) / 3)) * 10;
        if (foot < y + 8) return;
        JournalPages.flourish(g, x, foot - 8, right);
        g.drawString(font, tr("event.book.contacts", "Kontakte: %s", met.size()), x, foot, JournalPages.INK_RED, false);
        String names = String.join(", ", met);
        if (!met.isEmpty()) wrap(g, names, x, foot + 11, right - x, JournalPages.INK2);
    }

    private void right(GuiGraphics g, int mx, int my, float partial) {
        int[] r = book.right();
        int x = r[0] + 14, right = r[2] - 9, y = r[1] + 10;
        String state = ClientHunt.str("state");
        send = null;
        hint = null;
        answer.visible = false;
        if (state.equals("finale") || state.equals("delivered") || ClientHunt.bool("open")) {
            y = heading(g, tr("event.book.last_piece", "Dein letztes Stück"), x, y, right, JournalPages.INK_RED);
            JournalPages.flourish(g, x, y, right);
            y += 10;
            String word = ClientHunt.str("word");
            if (!word.isEmpty()) y = wrap(g, word, x, y, right - x, JournalPages.INK_BLUE) + 6;
            if (!ClientHunt.bool("open")) {
                String s = state.equals("delivered") ? tr("event.book.delivered", "Dein Stück liegt beim Schatz. Es fehlen noch %s.", ClientHunt.num("missing"))
                        : tr("event.book.bring", "Bring es zum Schatz. Er öffnet sich erst, wenn alle ihr Stück gebracht haben. Es fehlen noch %s.", ClientHunt.num("missing"));
                wrap(g, s, x, y, right - x, JournalPages.INK2);
            }
            return;
        }
        y = heading(g, tr("event.book.your_piece", "Dein Teil des Rätsels"), x, y, right, JournalPages.INK_RED);
        JournalPages.flourish(g, x, y, right);
        y += 10;
        String piece = ClientHunt.str("piece");
        if (state.equals("together") && !piece.isEmpty()) {
            String item = ClientHunt.str("piece_item");
            if (!item.isEmpty()) {
                g.blitSprite(JournalBook.sprite("slot"), x, y, 18, 18);
                g.renderItem(Ui.icon(item), x + 1, y + 1);
                y = wrap(g, tr("event.book.item", "Das hast du dafür bekommen."), x + 22, y + 5, right - x - 22, JournalPages.INK_FADE) + 6;
            }
            y = wrap(g, piece, x, y, right - x, JournalPages.INK) + 4;
            y = wrap(g, tr("event.book.only_you", "Nur du siehst das. Erzählt euch, was ihr habt."), x, y, right - x, JournalPages.INK_FADE) + 4;
            if (ClientHunt.has("hint")) {
                y = wrap(g, tr("event.book.hint", "Tipp: %s", ClientHunt.str("hint")), x, y, right - x, JournalPages.INK_GREEN) + 4;
            } else if (ClientHunt.bool("hint_ready")) {
                String label = tr("event.book.hint_button", "Tipp zeigen");
                hint = plate(g, label, x, y, mx, my, false);
                y += 22;
            } else if (ClientHunt.num("hint_in") > 0) {
                g.drawString(font, tr("event.book.hint_in", "Ein Tipp kommt in %s.", ClientHunt.clock(ClientHunt.num("hint_in"))), x, y, JournalPages.INK_FADE, false);
                y += 12;
            }
            String wrong = ClientHunt.str("wrong");
            if (!wrong.isEmpty()) wrap(g, tr("event.book.wrong", "Zuletzt geraten: %s. Leider nicht.", wrong), x, Math.min(y, r[3] - 56), right - x, JournalPages.INK_RED);
            answer.visible = true;
            g.fill(answer.getX() - 2, answer.getY() + answer.getHeight(), answer.getX() + answer.getWidth(), answer.getY() + answer.getHeight() + 1, JournalPages.INK2);
            answer.setTextColor(0xFF33231a);
            answer.setBordered(false);
            answer.render(g, mx, my, partial);
            send = plate(g, tr("event.book.send", "Antworten"), answer.getX() + answer.getWidth() + 6, answer.getY() - 4, mx, my, true);
            long sol = ClientHunt.num("solution_in");
            if (sol > 0) g.drawString(font, tr("event.book.solution_in", "Die Lösung kommt in %s.", ClientHunt.clock(sol)), x, r[3] - 14, JournalPages.INK_FADE, false);
            return;
        }
        String s = switch (state) {
            case "travel" -> tr("event.book.on_way", "Wenn ihr beide an der Station seid, steht hier dein Teil des Rätsels. Dein Partner hat den anderen.");
            case "wait" -> tr("event.book.waiting", "Du bist da! Sobald dein Partner ankommt, steht hier dein Teil des Rätsels.");
            case "solo" -> tr("event.book.solo_right", "Eine kleine Aufgabe, bis jemand frei ist: such, was hier versteckt liegt. Du wirst gleich gepaart, auch wenn du es nicht findest.");
            default -> ClientHunt.str("phase").equals("arrive") ? tr("event.book.rules", "So geht es: An jeder Station trefft ihr euch zu zweit. Jeder sieht nur seinen Teil des Rätsels, also erzählt euch, was ihr habt. Gelöst, und jeder bekommt eine neue Spur zu jemand Neuem. Am Ende bringt jeder sein letztes Stück zum Schatz.") : "";
        };
        if (!s.isEmpty()) y = wrap(g, s, x, y, right - x, JournalPages.INK2) + 8;
        String found = ClientHunt.str("found");
        if (!found.isEmpty() && !state.equals("solo")) y = wrap(g, tr("event.book.found", "Gefunden: %s", found), x, y, right - x, JournalPages.INK_GREEN) + 8;
        String last = ClientHunt.str("last");
        if (!last.isEmpty()) {
            JournalPages.flourish(g, x, y, right);
            y += 10;
            String kind = ClientHunt.str("last_kind");
            wrap(g, kind.equals("solution") ? tr("event.book.last_solution", "Die letzte Lösung war: %s", last) : tr("event.book.last_solved", "Zuletzt gelöst: %s", last), x, y,
                    right - x, JournalPages.INK2);
        }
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
        if (button == 0 && in(hint, mx, my)) {
            PacketDistributor.sendToServer(new EventNet.Act(EventNet.Act.HINT, ""));
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
            return true;
        }
        return super.mouseClicked(mx, my, button);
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
