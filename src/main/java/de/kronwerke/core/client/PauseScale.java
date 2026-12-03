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
            if (e.getNewScreen() instanceof PauseScreen) set(mc, 0);
            else if (mc.screen instanceof PauseScreen) set(mc, mc.options.guiScale().get());
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Closing e) -> {
            Minecraft mc = Minecraft.getInstance();
            if (e.getScreen() instanceof PauseScreen) set(mc, mc.options.guiScale().get());
        });
    }

    /** Sets the interface to the size an option's value stands for; 0 is the largest that fits. */
    private static void set(Minecraft mc, int option) {
        Window window = mc.getWindow();
        int scale = window.calculateScale(option, mc.isEnforceUnicode());
        if (scale != (int) window.getGuiScale()) window.setGuiScale(scale);
    }
}
