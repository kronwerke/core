package de.kronwerke.core.client.village;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;

import de.kronwerke.core.client.npc.NpcAssets;
import de.kronwerke.core.client.npc.NpcSpeech;
import de.kronwerke.core.client.ui.Ui;
import de.kronwerke.core.npc.NpcEntity;
import de.kronwerke.core.village.VillageNet;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * A conversation with a villager: the speech box with the line, and above it what the player
 * can answer. The line comes word by word with the voice where the figure speaks it for
 * this player, and letter by letter otherwise (no recording, the voice not here yet, or
 * somebody else's line running). A click shows the whole line, the next click goes on.
 * Answers are picked with the mouse or the number keys. Escape leaves; the movement keys
 * still walk, and walking away ends the conversation on the server.
 *
 * The server runs the conversation (village/Talks). This screen shows what it was sent and
 * sends back "go on", the number of an answer, or "leave".
 */
public final class TalkScreen extends Screen {
    private static final float LETTERS = 45f;                   // a second, where no voice sets the pace
    private static final int ROW = 15;

    private int serial, npc;
    private String kind = "", name = "", line = "";
    private int start;
    /** The line is said over what the figure does (a phrase), not as its act. */
    private boolean said;
    private String[] words = new String[0];
    private String text = "";
    private List<String> choices = List.of();
    private boolean more;
    private long shownAt;
    private boolean full, over, journal;
    private int hover = -1;
    private boolean hoverJournal;
    private final List<KeyMapping> walking = new ArrayList<>();

    private TalkScreen() {
        super(Component.empty());
    }

    /** The server's next line: shown in the open box, or a box is opened for it. */
    static void say(JsonObject o) {
        Minecraft mc = Minecraft.getInstance();
        TalkScreen s = mc.screen instanceof TalkScreen open && !open.over ? open : null;
        if (s == null) {
            if (mc.screen != null && !(mc.screen instanceof TalkScreen)) {
                // something else is open: the conversation is not shown over it, and the server is told it was left
                PacketDistributor.sendToServer(new VillageNet.Act(o.get("serial").getAsInt(), VillageNet.Act.LEAVE, 0, ""));
                return;
            }
            s = new TalkScreen();
            s.set(o);
            mc.setScreen(s);
        } else {
            s.set(o);
        }
    }

    /** The server ended the conversation; journal names a villager at whose page the journal opens. */
    static void end(int serial, String journal) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof TalkScreen s && s.serial == serial) {
            s.over = true;
            mc.setScreen(journal.isEmpty() ? null : new JournalScreen(journal));
        }
    }

    private void set(JsonObject o) {
        serial = o.get("serial").getAsInt();
        npc = o.get("npc").getAsInt();
        kind = o.get("kind").getAsString();
        name = o.get("name").getAsString();
        text = o.get("text").getAsString();
        words = text.isEmpty() ? new String[0] : text.split(" ");
        line = o.get("line").getAsString();
        start = o.get("start").getAsInt();
        said = o.has("said") && o.get("said").getAsBoolean();
        List<String> list = new ArrayList<>();
        if (o.get("choices") instanceof JsonArray a) for (JsonElement e : a) list.add(e.getAsString());
        choices = list;
        more = o.has("more") && o.get("more").getAsBoolean();
        shownAt = Util.getMillis();
        full = false;
        hover = -1;
    }

    // ---- how much of the line is to be seen ----

    /** How many words show, and (in out[0]) which one is being said right now, or -1. */
    private int shown(float partial, int[] out) {
        out[0] = -1;
        if (full) return words.length;
        float waited = (Util.getMillis() - shownAt) / 1000f;
        if (!line.isEmpty() && start >= 0 && minecraft.level != null) {
            Entity e = minecraft.level.getEntity(npc);
            NpcAssets.Lines lines = NpcAssets.lines(kind);
            NpcAssets.Line l = lines == null ? null : lines.lines().get(line);
            boolean speaking = e instanceof NpcEntity n && (said ? n.sayStart() == start && n.said().equals(line) : n.actStart() == start && n.act().equals("line:" + line));
            if (!speaking && waited < 0.6f) return 0;           // the figure's act is on its way, a tick behind this packet
            if (speaking && l != null && l.words().length > 0) {
                float at = (said ? ((int) minecraft.level.getGameTime() - start + partial) / 20f : ((NpcEntity) e).actSeconds(partial)) - l.lead();
                float[] last = l.words()[l.words().length - 1];
                if (at > last[1] + 0.3f) {
                    full = true;
                    return words.length;
                }
                if (l.text().equals(text) && l.words().length == words.length) {
                    int n = 0;
                    for (int i = 0; i < words.length; i++) {
                        if (l.words()[i][0] <= at + 0.02f) {
                            n = i + 1;
                            if (at < l.words()[i][1] + 0.05f) out[0] = i;
                        }
                    }
                    return n;
                }
                // another language than the recording's: its words spread over the time the voice takes
                return Math.max(0, Math.min(words.length, (int) Math.ceil(words.length * at / Math.max(0.5f, last[1]))));
            }
        }
        float letters = waited * LETTERS;
        int n = 0, seen = 0;
        for (String w : words) {
            if (seen > letters) break;
            seen += w.length() + 1;
            n++;
        }
        if (n >= words.length) full = true;
        return n;
    }

    /** The phrase the figure says over what it does while the box shows something else, in the game's language; empty if none. */
    private String aside(float partial) {
        if (minecraft.level == null || !(minecraft.level.getEntity(npc) instanceof NpcEntity n) || n.said().isEmpty()) return "";
        if (said && n.said().equals(line) && n.sayStart() == start) return "";
        NpcAssets.Lines lines = NpcAssets.lines(kind);
        NpcAssets.Line l = lines == null ? null : lines.lines().get(n.said());
        if (l == null || l.animation() != null) return "";
        float at = ((int) minecraft.level.getGameTime() - n.sayStart() + partial) / 20f;
        return at >= 0 && at <= l.end() + 1.5f ? l.text(minecraft.getLanguageManager().getSelected()) : "";
    }

    // ---- drawing ----

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        // the world stays to be seen: no veil and no blur over the villager one is talking to
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        int w = Math.min(330, width - 24);
        int x0 = (width - w) / 2;
        // the words in their lines
        List<int[]> at = new ArrayList<>();                     // per word: x, line
        int x = 0, row = 0;
        for (String word : words) {
            int ww = font.width(word);
            if (x > 0 && x + ww > w - 24) {
                x = 0;
                row++;
            }
            at.add(new int[] {x, row});
            x += ww + 4;
        }
        int rows = words.length == 0 ? 1 : row + 1;
        int h = Math.max(44, 22 + rows * 11);
        int y0 = height - h - 46;
        float rise = Math.max(0f, 1f - (Util.getMillis() - openedAt) / 180f);
        g.pose().pushPose();
        g.pose().translate(0, rise * 14, 0);

        NpcSpeech.panel(g, x0 - 1, y0 - 1, w + 2, h + 2, NpcSpeech.DARK, NpcSpeech.DARK, NpcSpeech.DARK);
        NpcSpeech.panel(g, x0, y0, w, h, NpcSpeech.FILL, NpcSpeech.EDGE, NpcSpeech.LIGHT);
        int nw = font.width(name) + 14;
        NpcSpeech.panel(g, x0 + 7, y0 - 10, nw + 2, 16, NpcSpeech.DARK, NpcSpeech.DARK, NpcSpeech.DARK);
        NpcSpeech.panel(g, x0 + 8, y0 - 9, nw, 14, NpcSpeech.PLATE, NpcSpeech.GOLD, 0xFF3F4D92);
        g.drawString(font, name, x0 + 15, y0 - 6, NpcSpeech.NAME, true);

        // the journal, on a small plate at the box's other corner
        String book = Component.translatableWithFallback("kronwerke.village.journal", "Tagebuch").getString();
        int bw = font.width(book) + 22;
        int bx = x0 + w - bw - 8, by = y0 - 9;
        hoverJournal = mouseX >= bx && mouseX < bx + bw && mouseY >= by && mouseY < by + 14;
        NpcSpeech.panel(g, bx - 1, by - 1, bw + 2, 16, NpcSpeech.DARK, NpcSpeech.DARK, NpcSpeech.DARK);
        NpcSpeech.panel(g, bx, by, bw, 14, hoverJournal ? 0xFF2A3570 : NpcSpeech.PLATE, hoverJournal ? NpcSpeech.GOLD : 0xFF3F4D92, 0xFF3F4D92);
        Ui.sign(g, "book", bx + 4, by + 2, hoverJournal ? NpcSpeech.NAME : 0xFFB9C4EE);
        g.drawString(font, book, bx + 17, by + 3, hoverJournal ? NpcSpeech.NAME : 0xFFB9C4EE, false);

        int[] now = new int[1];
        int n = shown(partial, now);
        for (int i = 0; i < n && i < words.length; i++) {
            g.drawString(font, words[i], x0 + 12 + at.get(i)[0], y0 + 11 + at.get(i)[1] * 11, i == now[0] ? NpcSpeech.NOW : NpcSpeech.SAID, true);
        }
        boolean all = n >= words.length;
        if (all && choices.isEmpty()) {
            // a small arrow that breathes: a click goes on (or ends the talk)
            int ax = x0 + w - 14, ay = y0 + h - 9 + (Util.getMillis() / 400 % 2 == 0 ? 0 : 1);
            int c = more ? NpcSpeech.NOW : 0xFF8C96C8;
            g.fill(ax, ay, ax + 5, ay + 1, c);
            g.fill(ax + 1, ay + 1, ax + 4, ay + 2, c);
            g.fill(ax + 2, ay + 2, ax + 3, ay + 3, c);
        }

        // what the player can answer, above the box, once the line is out
        hover = -1;
        int cw = 0;
        for (int i = 0; i < choices.size(); i++) cw = Math.max(cw, font.width(choices.get(i)));
        cw = Math.min(w - 16, cw + 30);
        // what the figure says over this (a phrase for what just happened), whole, in a small box of its own above the name,
        // beside the choices where they stand
        String aside = aside(partial);
        if (!aside.isEmpty()) {
            int aw = all && !choices.isEmpty() ? Math.max(80, w - cw - 12) : w;
            List<net.minecraft.util.FormattedCharSequence> rowsAside = font.split(Component.literal("\u201E" + aside + "\u201C").withStyle(net.minecraft.ChatFormatting.ITALIC), aw - 16);
            int ah = rowsAside.size() * 10 + 8, ay = y0 - 14 - ah, awide = 0;
            for (var r : rowsAside) awide = Math.max(awide, font.width(r));
            NpcSpeech.panel(g, x0 - 1, ay - 1, awide + 18, ah + 2, NpcSpeech.DARK, NpcSpeech.DARK, NpcSpeech.DARK);
            NpcSpeech.panel(g, x0, ay, awide + 16, ah, NpcSpeech.FILL, 0xFF2C6E9E, NpcSpeech.LIGHT);
            for (int i = 0; i < rowsAside.size(); i++) g.drawString(font, rowsAside.get(i), x0 + 8, ay + 5 + i * 10, 0xFFD7DEFA, true);
        }
        if (all && !choices.isEmpty()) {
            int cx = x0 + w - cw, cy = y0 - 16 - choices.size() * ROW;
            for (int i = 0; i < choices.size(); i++) {
                int ry = cy + i * ROW;
                boolean over = mouseX >= cx && mouseX < cx + cw && mouseY >= ry && mouseY < ry + ROW - 1;
                if (over) hover = i;
                NpcSpeech.panel(g, cx - 1, ry - 1, cw + 2, ROW + 1, NpcSpeech.DARK, NpcSpeech.DARK, NpcSpeech.DARK);
                NpcSpeech.panel(g, cx, ry, cw, ROW - 1, over ? 0xF0223069 : NpcSpeech.FILL, over ? NpcSpeech.EDGE : 0xFF2C6E9E, over ? 0xFF3F4D92 : NpcSpeech.LIGHT);
                // the number to press, on a gold plate like the name's
                g.fill(cx + 3, ry + 2, cx + 14, ry + ROW - 3, over ? NpcSpeech.GOLD : 0xFFB8963A);
                g.fill(cx + 4, ry + 3, cx + 13, ry + ROW - 4, NpcSpeech.PLATE);
                String number = String.valueOf(i + 1);
                g.drawString(font, number, cx + 9 - font.width(number) / 2, ry + 3, over ? NpcSpeech.NAME : 0xFFE7D9A0, false);
                g.drawString(font, Ui.fit(font, choices.get(i), cw - 24), cx + 19, ry + 3, over ? NpcSpeech.SAID : 0xFFD7DEFA, false);
            }
        }
        g.pose().popPose();
    }

    private final long openedAt = Util.getMillis();

    // ---- what the player does ----

    private void send(int what, int index) {
        PacketDistributor.sendToServer(new VillageNet.Act(serial, what, index, ""));
    }

    /** A click or the space bar: first the whole line, then on. */
    private void advance() {
        if (!full) {
            full = true;
            return;
        }
        if (choices.isEmpty()) send(VillageNet.Act.NEXT, 0);
    }

    private void leave(boolean toJournal) {
        journal = toJournal;
        onClose();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        if (hoverJournal) leave(true);
        else if (hover >= 0 && full) send(VillageNet.Act.CHOOSE, hover);
        else advance();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            leave(false);
            return true;
        }
        int number = key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9 ? key - GLFW.GLFW_KEY_1 : key >= GLFW.GLFW_KEY_KP_1 && key <= GLFW.GLFW_KEY_KP_9 ? key - GLFW.GLFW_KEY_KP_1 : -1;
        if (number >= 0) {
            if (!full) full = true;
            else if (number < choices.size()) send(VillageNet.Act.CHOOSE, number);
            return true;
        }
        if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (!minecraft.options.keyJump.matches(key, scan) || !full || choices.isEmpty()) advance();
            return true;
        }
        if (ClientVillage.JOURNAL.matches(key, scan)) {
            leave(true);
            return true;
        }
        // the keys that move the player still do: walking away is a way to leave
        InputConstants.Key pressed = InputConstants.getKey(key, scan);
        for (KeyMapping k : new KeyMapping[] {minecraft.options.keyUp, minecraft.options.keyDown, minecraft.options.keyLeft, minecraft.options.keyRight, minecraft.options.keySprint}) {
            if (k.matches(key, scan)) {
                KeyMapping.set(pressed, true);
                walking.add(k);
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean keyReleased(int key, int scan, int modifiers) {
        KeyMapping.set(InputConstants.getKey(key, scan), false);
        return super.keyReleased(key, scan, modifiers);
    }

    @Override
    public void removed() {
        for (KeyMapping k : walking) k.setDown(false);
        // closed by the player, or by another screen taking its place: the server is told
        if (!over) send(VillageNet.Act.LEAVE, 0);
        over = true;
    }

    @Override
    public void onClose() {
        boolean toJournal = journal;
        String at = kind;
        super.onClose();
        if (toJournal) minecraft.setScreen(new JournalScreen(at));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
