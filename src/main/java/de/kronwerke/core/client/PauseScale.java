package de.kronwerke.core.client;

import com.mojang.blaze3d.platform.Window;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The pause menu keeps its size: whatever interface size a player has chosen, the menu is
 * drawn at the largest size that fits the window (what the option's "Auto" gives). The pack
 * ships a small interface, and at that size the menu's column was a stamp in the corner.
 * Everything else follows the player's choice, the screens the menu opens included.
 *
 * The size is set before the menu lays itself out and taken back when it closes or another
 * screen takes its place; PauseScaleMixin keeps it while the window is resized.
 */
public final class PauseScale {
    private PauseScale() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (e.getNewScreen() instanceof PauseScreen && de.kronwerke.core.net.Switches.on(de.kronwerke.core.net.Switches.PAUSE_SIZE)) set(mc, 0);
            else if (mc.screen instanceof PauseScreen) set(mc, mc.options.guiScale().get());
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Closing e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (e.getScreen() instanceof PauseScreen) set(mc, mc.options.guiScale().get());
        });
    }

    private static boolean leaving;

    /**
     * True while the pause menu is up and not on its way out: whoever works out the interface's
     * size then gets the largest that fits (mixin/PauseScaleWindowMixin). FancyMenu does so on
     * its own when a layout's button asks for the screen to be built again, and the menu came
     * back at half its size (seen on 03.12.2026 with the button that moves the menu).
     */
    public static boolean keeps() {
        return !leaving && de.kronwerke.core.net.Switches.on(de.kronwerke.core.net.Switches.PAUSE_SIZE) && Minecraft.getInstance().screen instanceof PauseScreen;
    }

    /** Sets the interface to the size an option's value stands for; 0 is the largest that fits. */
    private static void set(Minecraft mc, int option) {
        Window window = mc.getWindow();
        leaving = option != 0;
        try {
            int scale = window.calculateScale(option, mc.isEnforceUnicode());
            if (scale != (int) window.getGuiScale()) window.setGuiScale(scale);
        } finally {
            leaving = false;
        }
    }
}
