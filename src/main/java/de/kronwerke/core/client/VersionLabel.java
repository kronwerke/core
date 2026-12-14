package de.kronwerke.core.client;

import java.util.jar.Manifest;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.pack.PackVersion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * A small grey line with what this game runs, "Kronwerke 1.0.3 · Core 1.0.3 · 128ced8", in a
 * lower corner of the title screen, the pause menu and the loading screen, so a screenshot
 * says which build it shows. On the title screen it stands at the lower right over the
 * game's copyright line (the lower left has the pack's own lines); in the pause menu at the
 * lower left, away from the column that slides in from the right; on the loading screen at
 * the lower right. Where a button lies there it moves up past it. The commit comes from the
 * jar's manifest (written by the build); the pack's version from kronwerke/pack.json.
 */
public final class VersionLabel {
    private static final int GREY = 0xFF9A9A9A;
    private static String text;

    private VersionLabel() {
    }

    /** After the pause menu's slide (client/PauseSlide), so the line stays where it is while the menu moves. */
    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Post e) -> {
            Screen s = e.getScreen();
            if (s instanceof TitleScreen) draw(e.getGuiGraphics(), s, true);
            else if (s instanceof PauseScreen) draw(e.getGuiGraphics(), s, false);
        });
    }

    public static String text() {
        if (text == null) {
            String pack = PackVersion.get();
            String core = ModList.get().getModContainerById(KronwerkeCore.MOD_ID).map(c -> c.getModInfo().getVersion().toString()).orElse("?");
            StringBuilder b = new StringBuilder("Kronwerke ").append(pack.isEmpty() ? "dev" : pack).append(" · Core ").append(core);
            String sha = commit();
            if (!sha.isEmpty()) b.append(" · ").append(sha);
            text = b.toString();
        }
        return text;
    }

    /** After the pack changed in the running game: the line is made anew. */
    public static void forget() {
        text = null;
    }

    private static String commit() {
        try {
            var file = ModList.get().getModFileById(KronwerkeCore.MOD_ID);
            if (file == null) return "";
            Manifest m = file.getFile().getSecureJar().moduleDataProvider().getManifest();
            String sha = m == null ? null : m.getMainAttributes().getValue("Kronwerke-Commit");
            return sha == null ? "dev" : sha;
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static void draw(GuiGraphics g, Screen s, boolean right) {
        Font font = Minecraft.getInstance().font;
        String t = text();
        int w = font.width(t), h = 9;
        int x = right ? s.width - w - 2 : 2, y = s.height - 10;
        // over the copyright line of the title screen, and past any button in the way
        for (int tries = 0; tries < 12; tries++) {
            AbstractWidget hit = null;
            for (GuiEventListener c : s.children()) {
                if (!(c instanceof AbstractWidget wd) || !wd.visible) continue;
                if (x < wd.getX() + wd.getWidth() && x + w > wd.getX() && y < wd.getY() + wd.getHeight() && y + h > wd.getY()) hit = wd;
            }
            if (hit == null) break;
            y = hit.getY() - h - 1;
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.drawString(font, t, x, y, GREY, false);
        g.pose().popPose();
    }

    /** The loading screen (mixin/VersionLabelLoadingMixin): the lower right, once the game's letters are loaded. */
    public static void drawLoading(GuiGraphics g, float alpha) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        // before the fonts are loaded every letter is the same box: nothing is drawn then
        if (font.width("i") == font.width("W") || alpha <= 0.05f) return;
        String t = text();
        int a = Math.min(255, (int) (alpha * 255));
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.drawString(font, t, g.guiWidth() - font.width(t) - 2, g.guiHeight() - 10, (a << 24) | (GREY & 0xFFFFFF), false);
        g.pose().popPose();
    }
}
