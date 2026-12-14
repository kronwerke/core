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
        return m == null ? null : m.getClass().getField("dimensionTitleRenderer").get(m);
    }

    private static void set(boolean hunt) {
        if (hunt == quiet) return;
        try {
            // the title manager keeps its own copy of the setting (its dimension renderer), which decides
            Object renderer = renderer();
            if (hunt) {
                before = enabled.getBoolean(dimensions);
                enabled.setBoolean(dimensions, false);
                if (renderer != null) {
                    Field on = renderer.getClass().getField("enabled");
                    beforeRenderer = on.getBoolean(renderer);
                    on.setBoolean(renderer, false);
                    renderer.getClass().getMethod("clearTimer").invoke(renderer);
                }
            } else {
                enabled.setBoolean(dimensions, before);
                if (renderer != null) renderer.getClass().getField("enabled").setBoolean(renderer, beforeRenderer);
            }
            quiet = hunt;
        } catch (ReflectiveOperationException | RuntimeException e) {
            quiet = hunt;
        }
    }
}
