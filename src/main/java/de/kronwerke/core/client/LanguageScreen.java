package de.kronwerke.core.client;

import de.kronwerke.core.client.ui.KwScreen;
import de.kronwerke.core.client.ui.Ui;
import de.kronwerke.core.client.ui.Works;
import de.kronwerke.core.config.KronwerkeClientConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The first thing a new player sees after the first join: Deutsch or English, as two sheets
 * pinned to the cabinet's board. The choice sets the game language and is remembered in the
 * client config; the screen never comes back unless languageChosen is set to false again.
 */
public final class LanguageScreen extends KwScreen {
    private final Screen parent;
    private int hoverCard = -1;

    private LanguageScreen(Screen parent) {
        super(Component.literal("Willkommen"));
        this.parent = parent;
    }

    private static boolean pending;
    private static int waited;

    /**
     * On joining: the question comes once the world is loaded and the player stands in it. Shown
     * right at the join it sat on top of the loading, which still has seconds of work to do
     * (recipes, JEI, the first chunks), and the screen looked frozen.
     */
    public static void showIfNeeded() {
        if (KronwerkeClientConfig.LANGUAGE_CHOSEN.get()) return;
        pending = true;
        waited = 0;
    }

    public static void clientTick() {
        if (!pending || de.kronwerke.core.camera.CameraClient.ON) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (mc.screen != null) {
            waited = 0; // still loading, or another screen: wait until the player sees the world
            return;
        }
        if (++waited < 40) return;
        pending = false;
        mc.setScreen(new LanguageScreen(null));
    }

    @Override
    protected int panelWidth() {
        return 356;
    }

    @Override
    protected int panelHeight() {
        return 220;
    }

    private void choose(String code) {
        apply(code);
        Minecraft.getInstance().setScreen(parent);
    }

    /** Sets the game's language, for the first question and for the switch in the /kw options. */
    public static void apply(String code) {
        Minecraft mc = Minecraft.getInstance();
        KronwerkeClientConfig.LANGUAGE_CHOSEN.set(true);
        KronwerkeClientConfig.SPEC.save();
        if (!code.equals(mc.options.languageCode)) {
            mc.options.languageCode = code;
            mc.options.save();
            // only the language files: a full resource reload (what vanilla does) loads every
            // texture and model of 250 mods again and froze the game until Windows said "not responding"
            mc.getLanguageManager().setSelected(code);
            mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
        }
    }

    private int cardX(int i) {
        return boardLeft() + 8 + i * (cardW() + 8);
    }

    private int cardW() {
        return (boardRight() - boardLeft() - 24) / 2;
    }

    /** The greeting in one line where the board is wide enough for it, else in two. */
    private boolean oneLine() {
        return font.width(Component.literal("Willkommen auf Kronwerke / Welcome to Kronwerke").withStyle(ChatFormatting.BOLD)) <= boardRight() - boardLeft() - 12;
    }

    private int cardY() {
        return top + HEAD + (oneLine() ? 46 : 54);
    }

    @Override
    protected void drawContent(GuiGraphics g, int mouseX, int mouseY, float partial) {
        int qy = top + HEAD + 22;
        if (oneLine()) {
            g.drawCenteredString(font, Component.literal("Willkommen auf Kronwerke / Welcome to Kronwerke").withStyle(ChatFormatting.BOLD), left + w / 2, top + HEAD + 10, Works.ON_WOOD_HEAD);
        } else {
            g.drawCenteredString(font, Component.literal("Willkommen auf Kronwerke").withStyle(ChatFormatting.BOLD), left + w / 2, top + HEAD + 7, Works.ON_WOOD_HEAD);
            g.drawCenteredString(font, Component.literal("Welcome to Kronwerke").withStyle(ChatFormatting.BOLD), left + w / 2, top + HEAD + 17, Works.ON_WOOD_HEAD);
            qy = top + HEAD + 30;
        }
        g.drawCenteredString(font, "Welche Sprache soll das Spiel haben?", left + w / 2, qy, Works.ON_WOOD);
        g.drawCenteredString(font, "Which language should the game use?", left + w / 2, qy + 10, Works.ON_WOOD_SOFT);
        String[][] cards = {{"Deutsch", "Quests, Menüs und Hinweise auf Deutsch", "Jederzeit in den Optionen änderbar"},
                {"English", "Menus, hints and items in English. The quest book is German for now, an English one follows.", "Can be changed in the options any time"}};
        hoverCard = -1;
        for (int i = 0; i < 2; i++) {
            int x = cardX(i), y = cardY(), cw = cardW(), ch = boardBottom() - 8 - y;
            // a low sheet reaches further down and sets its writing closer
            boolean tight = ch < 120;
            if (tight) ch += 3;
            boolean hover = in(mouseX, mouseY, x, y, x + cw, y + ch);
            if (hover) hoverCard = i;
            Works.sheet(g, x, y, x + cw, y + ch);
            if (hover) {
                // the sheet under the mouse warms up in the lamp's light
                float p = Ui.pulse(1600);
                g.fill(x + 1, y + 1, x + cw - 3, y + ch - 3, Ui.withAlpha(Works.GLOW[2], (int) (40 + 30 * p)));
            }
            int cx = x + (cw - 2) / 2;
            centred(g, Component.literal(cards[i][0]).withStyle(ChatFormatting.BOLD), cx, y + (tight ? 7 : 14), hover ? Works.INK_RED : Works.INK);
            Works.flourish(g, x + 16, y + (tight ? 18 : 26), x + cw - 18);
            int ty = y + (tight ? 24 : 38);
            for (var line : font.split(Component.literal(cards[i][1]), cw - 18)) {
                g.drawString(font, line, cx - font.width(line) / 2, ty, Works.INK2, false);
                ty += 10;
            }
            ty += tight ? 2 : 4;
            for (var line : font.split(Component.literal(cards[i][2]), cw - 18)) {
                g.drawString(font, line, cx - font.width(line) / 2, ty, Works.INK_FADE, false);
                ty += 10;
            }
        }
    }

    private void centred(GuiGraphics g, Component c, int cx, int y, int colour) {
        g.drawString(font, c, cx - font.width(c) / 2, y, colour, false);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (hoverCard >= 0 && button == 0) {
            Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
            choose(hoverCard == 0 ? "de_de" : "en_us");
            return true;
        }
        return false;
    }

    @Override
    protected boolean closable() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
