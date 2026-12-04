package de.kronwerke.core.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The pause menu slides in and out (asked by Samuel on 04.12.2026): with the column on the
 * right it comes from the right edge, with the column in the middle from above, and it
 * leaves the way it came when the player goes back to the game.
 *
 * Everything the menu is drawn with (the game's buttons and the pack's layout over them) is
 * drawn shifted, from wholly outside the screen to its place. The darkening and the blur
 * behind it stay where they are and come and go with it (mixin/PauseSlideBackMixin,
 * mixin/PauseSlideBlurMixin).
 * Going out needs the menu a moment longer than the game would keep it: when the player
 * leaves with Escape or "Back to Game", the close is held back for the length of the way
 * out and done then (mixin/PauseSlideMixin). Every other way out of the menu (a button that
 * opens another screen, a pack button that closes it to press a key, the game itself) is
 * as fast as before.
 */
public final class PauseSlide {
    private static final long IN = 240_000_000L, OUT = 140_000_000L;
    private static final float EDGE = 12f;         // how far past the screen's edge the way starts

    private static long openedAt, closingAt;
    private static boolean closeNow, shifted;

    private PauseSlide() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening e) -> {
            closingAt = 0;
            // only out of the game: coming back from the options, the menu is simply there again
            if (e.getNewScreen() instanceof PauseScreen && e.getCurrentScreen() == null) openedAt = System.nanoTime();
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ScreenEvent.Render.Pre e) -> {
            float[] by = by(e.getScreen());
            if (by == null) return;
            e.getGuiGraphics().pose().pushPose();
            e.getGuiGraphics().pose().translate(by[0], by[1], 0f);
            shifted = true;
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ScreenEvent.Render.Post e) -> {
            if (shifted) {
                shifted = false;
                e.getGuiGraphics().pose().popPose();
            }
        });
        // the way out ends before a frame is drawn, never while the menu is being drawn (FancyMenu, whose screen
        // would be gone under its hands, showed its menu bar for a frame); and in the tick, for a window that is not drawn
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> finish());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> finish());
    }

    private static boolean on() {
        return de.kronwerke.core.net.Switches.on(de.kronwerke.core.net.Switches.PAUSE_SLIDE);
    }

    /** How much of its way the menu still has before it (1: outside, 0: in its place); out of the game's clock, not its ticks. */
    private static float off(Screen screen) {
        if (!(screen instanceof PauseScreen) || !on()) return 0f;
        long now = System.nanoTime();
        if (closingAt != 0) {
            float p = Math.min(1f, (now - closingAt) / (float) OUT);
            return p * p;
        }
        float p = Math.min(1f, (now - openedAt) / (float) IN);
        return (1f - p) * (1f - p) * (1f - p);
    }

    /** How far the menu is off its place right now, in interface pixels; null when it is where it belongs. */
    public static float[] by(Screen screen) {
        float off = off(screen);
        if (off <= 0f) return null;
        // the game's own buttons say where the pack's layout put the column
        float sum = 0, left = screen.width, bottom = 0;
        int n = 0;
        for (GuiEventListener child : screen.children()) {
            if (child instanceof AbstractWidget w && w.visible) {
                sum += w.getX() + w.getWidth() / 2f;
                left = Math.min(left, w.getX());
                bottom = Math.max(bottom, w.getY() + w.getHeight());
                n++;
            }
        }
        if (n == 0) return null;
        boolean right = sum / n > screen.width * 0.6f;
        return right ? new float[] {off * (screen.width - left + EDGE), 0f} : new float[] {0f, -off * (bottom + EDGE)};
    }

    /** How much of the darkening and the blur behind the menu shows right now: 1 when the menu is in its place. */
    public static float shown(Screen screen) {
        return 1f - off(screen);
    }

    /**
     * The game is about to put another screen (or none) in the menu's place. True holds that back:
     * only for the player's own way back into the game, and only once.
     */
    public static boolean hold(Minecraft mc, Screen next) {
        if (closeNow || next != null || !(mc.screen instanceof PauseScreen) || mc.level == null || !on()) return false;
        if (closingAt != 0) return true;
        if (!byThePlayer()) return false;
        closingAt = System.nanoTime();
        return true;
    }

    /**
     * Escape (Screen.onClose) or the menu's own "Back to Game", and nothing of FancyMenu's between that and
     * the close: a pack button that closes the menu to do something goes through FancyMenu and is not held.
     * FancyMenu also stands under every key and click of a screen, which is why only the nearest of the two counts.
     */
    private static boolean byThePlayer() {
        return StackWalker.getInstance().walk(frames -> frames.limit(24).map(f -> {
            String c = f.getClassName();
            if (c.startsWith("de.keksuccino.")) return Boolean.FALSE;
            if (c.equals("net.minecraft.client.gui.screens.Screen") && f.getMethodName().equals("onClose")) return Boolean.TRUE;
            if (c.equals("net.minecraft.client.gui.screens.PauseScreen") && f.getMethodName().startsWith("lambda$createPauseMenu")) return Boolean.TRUE;
            return null;
        }).filter(java.util.Objects::nonNull).findFirst().orElse(Boolean.FALSE));
    }

    private static void finish() {
        if (closingAt == 0 || System.nanoTime() - closingAt < OUT) return;
        Minecraft mc = Minecraft.getInstance();
        closingAt = 0;
        if (!(mc.screen instanceof PauseScreen)) return;
        closeNow = true;
        try {
            mc.setScreen(null);
        } finally {
            closeNow = false;
        }
    }
}
