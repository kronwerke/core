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
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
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
 * if it is another one than this game's, a button offers the update.
 *
 * Since 04.12.2026 an update that changes no mod file is done in the open game (LiveUpdate):
 * the button says so and does it, and the game stays open. For every other update the button
 * closes the game, and the next start does the rest.
 *
 * The same at the server's door: a game that is turned away for its pack (pack/PackGate) does
 * not show the sentence and leave the player with it. It brings the pack to the server's
 * version if that can be done in the open game and joins again by itself; if not, it asks
 * whether to close the game.
 */
public final class PackUpdate {
    private static final String STATUS = System.getProperty("kronwerke.status", "https://kronwerke.com/api/status");
    private static final long EVERY = 60_000;
    private static volatile String server = "";
    private static long asked;
    private static Button button;
    /** What the sync said about the way to the server's version, and for which version it was asked. */
    private static volatile LiveUpdate.Result plan;
    private static String plannedFor = "";
    /** The door: the version the server named when it turned this game away, when that was, and where the game was going. */
    private static volatile String doorVersion = "";
    private static volatile long doorAt;
    private static volatile ServerAddress lastAddress;
    private static volatile ServerData lastServer;

    private PackUpdate() {
    }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Init.Post e) -> {
            if (!(e.getScreen() instanceof TitleScreen screen) || PackVersion.get().isEmpty()) return;
            ask();
            // left of the pack's big join button (the title layout of the pack: a column 148 wide, 164 from the right
            // edge, the join button at 78 and 32 high): a game that is behind is not let in, so the update stands
            // next to the way in. At the top right it lay over the logo.
            button = Button.builder(Component.empty(), b -> update(screen)).bounds(screen.width - 164 - 4 - 180, 84, 180, 20).build();
            button.visible = false;
            e.addListener(button);
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Render.Pre e) -> {
            if (!(e.getScreen() instanceof TitleScreen) || button == null) return;
            ask();
            String v = server;
            boolean behind = !v.isEmpty() && !v.equals(PackVersion.get());
            if (behind && !v.equals(plannedFor)) {
                plannedFor = v;
                plan = null;
                LiveUpdate.plan(v).thenAccept(r -> plan = r);
            }
            if (behind) button.setMessage(Component.translatable(live(v) ? "kronwerke.update.button.live" : "kronwerke.update.button", v));
            button.visible = behind;
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening e) -> {
            if (!(e.getNewScreen() instanceof DisconnectedScreen) || System.currentTimeMillis() - doorAt > 15_000) return;
            doorAt = 0;
            String v = doorVersion;
            if (v.equals(PackVersion.get())) return;
            Minecraft mc = Minecraft.getInstance();
            ServerAddress address = lastAddress;
            ServerData data = lastServer;
            Screen title = new TitleScreen();
            e.setNewScreen(new PackUpdateScreen(title, v, () -> {
                if (address != null) ConnectScreen.startConnecting(new JoinMultiplayerScreen(title), mc, address, data, false, null);
                else mc.setScreen(title);
            }));
        });
    }

    private static boolean live(String version) {
        LiveUpdate.Result p = plan;
        return p != null && p.kind() == LiveUpdate.Kind.LIVE && version.equals(p.version());
    }

    /** The server said at its door which pack it runs (pack/PackGate), and it is not this game's. */
    public static void door(String version) {
        if (version.isEmpty() || version.equals(PackVersion.get())) return;
        if (version.matches("\\d+\\.\\d+\\.\\d+")) server = version;
        doorVersion = version;
        doorAt = System.currentTimeMillis();
    }

    /** Where the game is connecting to (mixin/ConnectMemoMixin), to go there again after an update at the door. */
    public static void connecting(ServerAddress address, ServerData data) {
        lastAddress = address;
        lastServer = data;
    }

    private static void update(Screen back) {
        Minecraft mc = Minecraft.getInstance();
        String v = server;
        LiveUpdate.Result p = plan;
        // known to need a start: ask at once. Otherwise try the open game; the screen falls back to the question
        if (p != null && p.kind() == LiveUpdate.Kind.RESTART && v.equals(p.version())) confirm(back, v);
        else mc.setScreen(new PackUpdateScreen(back, v, () -> mc.setScreen(new TitleScreen())));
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

    /** The old way: the game closes, its next start syncs. */
    static void confirm(Screen back, String version) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new ConfirmScreen(yes -> {
            if (yes) mc.stop();
            else mc.setScreen(back);
        }, Component.translatable("kronwerke.update.title"), Component.translatable("kronwerke.update.text", version)));
    }
}
