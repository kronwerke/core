package de.kronwerke.core.client.village;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The scavenger hunt in a game: what the server last said the book and the corner of the
 * screen show (packet hunt_view), and in a train what passes its windows (client/event).
 * Nothing is decided here; while the hunt is on, the journal's key opens the hunt's book instead.
 */
public final class ClientHunt {
    private static JsonObject view = new JsonObject();
    /** When the view came: the countdowns in it run on from there between two views. */
    private static long received;

    private ClientHunt() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            view = new JsonObject();
        });
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Post e) -> HuntHud.draw(e.getGuiGraphics()));
        de.kronwerke.core.client.event.TrainFx.register();
        de.kronwerke.core.client.event.Scenery.register();
        de.kronwerke.core.client.event.Storm.register();
        de.kronwerke.core.client.event.QuietTitles.register();
    }

    public static boolean active() {
        return bool("on");
    }

    /**
     * The game is a commentator's (event/EventCast): the view is the followed player's train and
     * state, without anything of theirs to read; the corner, the book and the titles are not theirs.
     */
    public static boolean caster() {
        return active() && bool("cast");
    }

    public static boolean flag(String key) {
        return bool(key);
    }

    public static List<String> listOf(String key) {
        return list(key);
    }

    public static String clockOf(long seconds) {
        return clock(seconds);
    }

    public static void view(JsonObject o) {
        view = o;
        received = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        if (o.has("open_book") && active() && !caster() && mc.player != null && !(mc.screen instanceof HuntBook)) mc.setScreen(new HuntBook());
    }

    public static String str(String key) {
        return view.has(key) && view.get(key).isJsonPrimitive() ? view.get(key).getAsString() : "";
    }

    static long num(String key) {
        return view.has(key) && view.get(key).isJsonPrimitive() && view.getAsJsonPrimitive(key).isNumber() ? view.get(key).getAsLong() : -1;
    }

    /** Seconds still to go of a countdown the view gave ("hint_in"), counted on since it came; -1 when there is none. */
    static long left(String key) {
        long n = num(key);
        if (n < 0 || str("phase").equals("pause")) return n;
        return Math.max(0, n - (System.currentTimeMillis() - received) / 1000);
    }

    static boolean bool(String key) {
        return view.has(key) && view.get(key).isJsonPrimitive() && view.get(key).getAsBoolean();
    }

    /** A part of the view that is an object (the scenery of a train), or null. */
    public static JsonObject object(String key) {
        return view.get(key) instanceof JsonObject o ? o : null;
    }

    static boolean has(String key) {
        return view.has(key);
    }

    static List<String> list(String key) {
        List<String> out = new ArrayList<>();
        if (view.get(key) instanceof JsonArray a) for (JsonElement e : a) out.add(e.getAsString());
        return out;
    }

    /** "1:05" for seconds. */
    static String clock(long seconds) {
        return (seconds / 60) + ":" + String.format("%02d", seconds % 60);
    }
}
