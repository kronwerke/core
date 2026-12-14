package de.kronwerke.core.client.event;

import java.lang.reflect.Field;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.client.village.ClientHunt;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * No dimension titles of Traveler's Titles while a hunt runs: every ride goes from the lobby into
 * the train's world and out into a station, and each change would put "Overworld" in big letters
 * over the arrival. Only the setting in memory is switched (its field), never its file, and it
 * comes back as it was when the hunt ends or the player leaves.
 */
public final class QuietTitles {
    private static Object dimensions;
    private static Field enabled;
    private static Field manager;
    private static Field rendererField;
    private static Field rendererOn;
    private static java.lang.reflect.Method clear;
    private static boolean quiet;
    private static boolean before;
    private static boolean beforeRenderer;

    private QuietTitles() {
    }

    public static void register() {
        if (!ModList.get().isLoaded("travelerstitles")) return;
        try {
            Class<?> common = Class.forName("com.yungnickyoung.minecraft.travelerstitles.TravelersTitlesCommon");
            Object config = common.getField("CONFIG").get(null);
            dimensions = config.getClass().getField("dimensions").get(config);
            enabled = dimensions.getClass().getField("enabled");
            manager = common.getField("titleManager");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            KronwerkeCore.LOGGER.info("Traveler's Titles not reachable, its dimension titles stay as they are: {}", e.toString());
            return;
        }
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> set(ClientHunt.active()));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> set(false));
    }

    private static Object renderer() throws ReflectiveOperationException {
        Object m = manager.get(null);
        if (m == null) return null;
        if (rendererField == null) rendererField = m.getClass().getField("dimensionTitleRenderer");
        Object r = rendererField.get(m);
        if (r != null && rendererOn == null) {
            rendererOn = r.getClass().getField("enabled");
            clear = r.getClass().getMethod("clearTimer");
        }
        return r;
    }

    /**
     * Runs every tick, not only when the hunt starts: Traveler's Titles reads its file again on
     * every config reload and then switches its renderer back on, which let "???" (the train's
     * world has no title) through in the middle of a hunt.
     */
    private static void set(boolean hunt) {
        if (!hunt && !quiet) return;
        try {
            Object renderer = renderer();
            if (hunt) {
                if (!quiet) {
                    before = enabled.getBoolean(dimensions);
                    beforeRenderer = renderer == null || rendererOn.getBoolean(renderer);
                }
                enabled.setBoolean(dimensions, false);
                if (renderer != null && rendererOn.getBoolean(renderer)) {
                    rendererOn.setBoolean(renderer, false);
                    clear.invoke(renderer);
                }
                quiet = true;
            } else {
                enabled.setBoolean(dimensions, before);
                if (renderer != null) rendererOn.setBoolean(renderer, beforeRenderer);
                quiet = false;
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            quiet = hunt;
        }
    }
}
