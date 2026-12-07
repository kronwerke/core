package de.kronwerke.core.client.village;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import de.kronwerke.core.event.EventNet;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The scavenger hunt in a game: what the server last said the book and the corner of the
 * screen show (packet hunt_view) and where the arrow points (hunt_marks). Nothing is decided
 * here; while the hunt is on, the journal's key opens the hunt's book instead.
 */
public final class ClientHunt {
    private static JsonObject view = new JsonObject();
    private static EventNet.Marks marks;

    private ClientHunt() {
    }

    static void register() {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            view = new JsonObject();
            marks = null;
        });
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Post e) -> HuntHud.draw(e.getGuiGraphics()));
    }

    public static boolean active() {
        return bool("on");
    }

    public static void view(JsonObject o) {
        view = o;
        if (!active()) marks = null;
        Minecraft mc = Minecraft.getInstance();
        if (o.has("open_book") && active() && mc.player != null && !(mc.screen instanceof HuntBook)) mc.setScreen(new HuntBook());
    }

    public static void marks(EventNet.Marks m) {
        marks = m;
    }

    static EventNet.Marks marks() {
        return marks;
    }

    static String str(String key) {
        return view.has(key) && view.get(key).isJsonPrimitive() ? view.get(key).getAsString() : "";
    }

    static long num(String key) {
        return view.has(key) && view.get(key).isJsonPrimitive() && view.getAsJsonPrimitive(key).isNumber() ? view.get(key).getAsLong() : -1;
    }

    static boolean bool(String key) {
        return view.has(key) && view.get(key).isJsonPrimitive() && view.get(key).getAsBoolean();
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
