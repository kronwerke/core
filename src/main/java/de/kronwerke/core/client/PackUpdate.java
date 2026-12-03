package de.kronwerke.core.client;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.pack.PackVersion;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The update button of the title screen.
 *
 * The pack brings itself up to date whenever the game starts (the starter and the sync, see
 * the updater project). A game that is already open cannot do that: its mods are in use. So
 * the title screen asks the server's status page now and then which pack the server runs, and
 * if it is another one than this game's, a button offers the update: it closes the game, and
 * the next start does the rest.
 */
public final class PackUpdate {
    private static final String STATUS = System.getProperty("kronwerke.status", "https://kronwerke.com/api/status");
    private static final long EVERY = 60_000;
    private static volatile String server = "";
    private static long asked;
    private static Button button;

    private PackUpdate() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post e) -> {
            if (!(e.getScreen() instanceof TitleScreen screen) || PackVersion.get().isEmpty()) return;
            ask();
            // left of the pack's big join button (the title layout of the pack: a column 148 wide, 164 from the right
            // edge, the join button at 78 and 32 high): a game that is behind is not let in, so the update stands
            // next to the way in. At the top right it lay over the logo.
            button = Button.builder(Component.empty(), b -> confirm(screen)).bounds(screen.width - 164 - 4 - 150, 84, 150, 20).build();
            button.visible = false;
            e.addListener(button);
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Pre e) -> {
            if (!(e.getScreen() instanceof TitleScreen) || button == null) return;
            ask();
            String v = server;
            boolean behind = !v.isEmpty() && !v.equals(PackVersion.get());
            if (behind) button.setMessage(Component.translatable("kronwerke.update.button", v));
            button.visible = behind;
        });
    }

    /** Asks the status page which pack the server runs, at most once a minute, off the game's thread. */
    private static void ask() {
        long now = System.currentTimeMillis();
        if (now - asked < EVERY) return;
        asked = now;
        try {
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build()
                    .sendAsync(HttpRequest.newBuilder(URI.create(STATUS)).timeout(Duration.ofSeconds(8)).header("User-Agent", "kronwerke-core").build(), HttpResponse.BodyHandlers.ofString())
                    .thenAccept(r -> {
                        try {
                            JsonObject s = JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonObject("server");
                            String v = s != null && s.has("pack") ? s.get("pack").getAsString() : "";
                            if (v.matches("\\d+\\.\\d+\\.\\d+")) server = v;
                        } catch (RuntimeException e) {
                            KronwerkeCore.LOGGER.debug("Pack update: the status page's answer could not be read", e);
                        }
                    }).exceptionally(e -> null);
        } catch (RuntimeException e) {
            KronwerkeCore.LOGGER.debug("Pack update: the status page could not be asked", e);
        }
    }

    private static void confirm(Screen back) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new ConfirmScreen(yes -> {
            if (yes) mc.stop();
            else mc.setScreen(back);
        }, Component.translatable("kronwerke.update.title"), Component.translatable("kronwerke.update.text", server)));
    }
}
