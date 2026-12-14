package de.kronwerke.core.client.village;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;

import de.kronwerke.core.village.VillageNet;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * The village in a game: what the server last said the journal and the tracker show
 * (packet village_view), the conversation it runs for this player, and the journal's key.
 * Nothing is decided here; the game shows what it is told and sends what the player did.
 */
public final class ClientVillage {
    /** type: give, have, craft, kill, catch, explore, talk, visit, counter; icon: the item it wants as the data names it (Ui.icon), if it wants one. */
    public record Task(Component label, long have, long need, String type, String icon) {
        public boolean done() {
            return have >= need;
        }
    }

    /** kind: item, unlock, points, counter or buff; icon: the item as the data names it (Ui.icon) for an item. */
    public record Reward(Component label, String icon, String kind) {
    }

    /**
     * repeat: "daily", "weekly", a number of seconds, or empty for a quest that is done once. runs: how often it was
     * finished. offered: a finished one can be taken again now. again: when it will be (seconds since 1970), 0 when it
     * is on offer or no day for it is in sight.
     */
    public record Quest(String id, String title, String text, boolean done, boolean ready, boolean auto, String repeat, int runs, boolean offered, long again,
            List<Task> tasks, List<Reward> rewards) {
        public boolean repeats() {
            return !repeat.isEmpty();
        }
    }

    public record Villager(String kind, String name, boolean offer, List<Quest> quests, List<Opens> opens) {
    }

    /** Something the villager opens for the player (a lock that names it), and whether it has. */
    public record Opens(String name, String text, boolean open) {
    }

    public record Points(String name, long value) {
    }

    public record View(List<Villager> villagers, List<Points> points, List<String> unlocks, List<Component> buffs, String followed, String season) {
        static final View EMPTY = new View(List.of(), List.of(), List.of(), List.of(), "", "");
    }

    /** The journal's key. Every key of the pack is taken twice already; the comma is free. */
    public static final KeyMapping JOURNAL = new KeyMapping("key.kronwerke.journal", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_COMMA, "key.categories.kronwerke");

    private static View view = View.EMPTY;

    private ClientVillage() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((RegisterKeyMappingsEvent e) -> e.register(JOURNAL));
        // an item the journal draws may carry components that name the server's registry entries
        de.kronwerke.core.village.ItemSpecs.client = () -> {
            var connection = Minecraft.getInstance().getConnection();
            return connection == null ? null : connection.registryAccess();
        };
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            view = View.EMPTY;
            de.kronwerke.core.client.ui.Ui.forgetIcons();
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            // while a scavenger hunt is on, the key opens its book
            while (JOURNAL.consumeClick()) if (mc.screen == null && mc.player != null) mc.setScreen(ClientHunt.active() && !ClientHunt.caster() ? new HuntBook() : new JournalScreen(""));
        });
        NeoForge.EVENT_BUS.addListener((RenderGuiEvent.Post e) -> QuestTracker.draw(e.getGuiGraphics()));
        ClientHunt.register();
        de.kronwerke.core.client.event.Caster.register(modBus);
    }

    public static View view() {
        return view;
    }

    /** The villager a quest belongs to and the quest, or null. */
    public static Quest quest(String id) {
        for (Villager v : view.villagers()) for (Quest q : v.quests()) if (q.id().equals(id)) return q;
        return null;
    }

    public static Villager villagerOf(String quest) {
        for (Villager v : view.villagers()) for (Quest q : v.quests()) if (q.id().equals(quest)) return v;
        return null;
    }

    /** The server's word on what the journal and the tracker show. */
    public static void view(JsonObject o) {
        Minecraft mc = Minecraft.getInstance();
        var registries = mc.level != null ? mc.level.registryAccess() : net.minecraft.core.RegistryAccess.EMPTY;
        List<Villager> villagers = new ArrayList<>();
        for (JsonElement ve : array(o, "villagers")) {
            JsonObject v = ve.getAsJsonObject();
            List<Quest> quests = new ArrayList<>();
            for (JsonElement qe : array(v, "quests")) {
                JsonObject q = qe.getAsJsonObject();
                List<Task> tasks = new ArrayList<>();
                for (JsonElement te : array(q, "tasks")) {
                    JsonObject t = te.getAsJsonObject();
                    tasks.add(new Task(component(str(t, "label"), registries), t.get("have").getAsLong(), t.get("need").getAsLong(), str(t, "type"), str(t, "icon")));
                }
                List<Reward> rewards = new ArrayList<>();
                for (JsonElement re : array(q, "rewards")) {
                    JsonObject r = re.getAsJsonObject();
                    rewards.add(new Reward(component(str(r, "label"), registries), str(r, "icon"), str(r, "kind")));
                }
                quests.add(new Quest(str(q, "id"), str(q, "title"), str(q, "text"), "done".equals(str(q, "state")), bool(q, "ready"), bool(q, "auto"), str(q, "repeat"),
                        (int) num(q, "runs"), bool(q, "offered"), num(q, "again"), tasks, rewards));
            }
            List<Opens> opens = new ArrayList<>();
            for (JsonElement le : array(v, "opens")) {
                JsonObject l = le.getAsJsonObject();
                opens.add(new Opens(str(l, "name"), str(l, "text"), bool(l, "open")));
            }
            villagers.add(new Villager(str(v, "kind"), str(v, "name"), bool(v, "offer"), quests, opens));
        }
        List<Points> points = new ArrayList<>();
        for (JsonElement pe : array(o, "points")) points.add(new Points(str(pe.getAsJsonObject(), "name"), pe.getAsJsonObject().get("value").getAsLong()));
        List<String> unlocks = new ArrayList<>();
        for (JsonElement ue : array(o, "unlocks")) unlocks.add(ue.getAsString());
        List<Component> buffs = new ArrayList<>();
        for (JsonElement be : array(o, "buffs")) buffs.add(component(be.getAsString(), registries));
        view = new View(villagers, points, unlocks, buffs, str(o, "followed"), str(o, "season"));
    }

    /** A line of the conversation the server runs for this player. */
    public static void say(JsonObject o) {
        TalkScreen.say(o);
    }

    public static void end(VillageNet.End end) {
        TalkScreen.end(end.serial(), end.journal());
    }

    private static Component component(String json, net.minecraft.core.HolderLookup.Provider registries) {
        try {
            Component c = Component.Serializer.fromJson(json, registries);
            return c == null ? Component.empty() : c;
        } catch (RuntimeException e) {
            return Component.literal(json);
        }
    }

    private static JsonArray array(JsonObject o, String key) {
        return o.get(key) instanceof JsonArray a ? a : new JsonArray();
    }

    private static String str(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : "";
    }

    private static long num(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.getAsJsonPrimitive(key).isNumber() ? o.get(key).getAsLong() : 0;
    }

    private static boolean bool(JsonObject o, String key) {
        return o.has(key) && o.get(key).isJsonPrimitive() && o.get(key).getAsBoolean();
    }
}
