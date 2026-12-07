package de.kronwerke.core.lock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import de.kronwerke.core.KronwerkeCore;
import de.kronwerke.core.village.logic.LockRule;
import de.kronwerke.core.village.logic.Texts;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Client only: the village's locks and what the local player has unlocked, as the server
 * last said (packet village_locks). The game only shows with it: the mark on a locked item,
 * its tooltip, EMI's list. The server keeps the item out of the hand whatever a game thinks.
 *
 * The server says it again whenever the player's unlocks or the locks change; everything
 * worked out before is dropped then and EMI's list is cut anew, so an unlock holds at once.
 */
public final class ClientUnlocks {
    private static volatile LockIndex index = LockIndex.EMPTY;
    private static volatile Set<String> unlocks = Set.of();
    private static volatile Map<String, JsonElement> names = Map.of();
    private static Runnable onChange = () -> {
    };

    private ClientUnlocks() {
    }

    /** Called on the client's thread after the locks or the unlocks changed. */
    public static void onChange(Runnable r) {
        onChange = r;
    }

    /** The server's word. */
    public static void told(JsonObject o) {
        List<LockRule> rules = new ArrayList<>();
        if (o.get("locks") instanceof JsonArray a) {
            for (int i = 0; i < a.size(); i++) {
                try {
                    rules.add(LockRule.parse(a.get(i).getAsJsonObject(), i));
                } catch (RuntimeException e) {
                    KronwerkeCore.LOGGER.warn("village: a lock the server sent does not read: {}", e.getMessage());
                }
            }
        }
        Set<String> has = new HashSet<>();
        if (o.get("unlocks") instanceof JsonArray a) for (JsonElement e : a) has.add(e.getAsString());
        Map<String, JsonElement> who = new HashMap<>();
        if (o.get("names") instanceof JsonObject n) n.entrySet().forEach(e -> who.put(e.getKey(), e.getValue()));
        LockIndex.registries = () -> {
            var connection = Minecraft.getInstance().getConnection();
            return connection == null ? null : connection.registryAccess();
        };
        index = new LockIndex(rules);
        unlocks = Set.copyOf(has);
        names = Map.copyOf(who);
        KronwerkeCore.LOGGER.info("village: {} locks, {} of the player's unlocks", rules.size(), has.size());
        onChange.run();
    }

    /** Left the server: its locks are not the next one's. */
    public static void forget() {
        boolean had = !index.empty();
        index = LockIndex.EMPTY;
        unlocks = Set.of();
        names = Map.of();
        if (had) onChange.run();
    }

    /** The tags came anew. */
    public static void tags() {
        index.forget();
    }

    public static boolean active() {
        return !index.empty();
    }

    /** The lock that keeps the local player from using the stack, or null. */
    public static LockRule locking(ItemStack stack) {
        LockIndex i = index;
        return i.empty() ? null : i.locking(stack, unlocks);
    }

    /** Whether EMI leaves the item out of its list (a lock with show: hide that is not lifted). */
    public static boolean hidden(Item item) {
        LockIndex i = index;
        return !i.empty() && i.hidden(item, unlocks);
    }

    private static String lang() {
        return Texts.lang(Minecraft.getInstance().getLanguageManager().getSelected());
    }

    /** What a locked item's tooltip says under its name: who to learn it from, the lock's sentence, and that it can be carried. */
    public static List<Component> lines(LockRule r) {
        String lang = lang();
        List<Component> out = new ArrayList<>();
        if (r.from().isEmpty()) {
            out.add(Component.translatableWithFallback("kronwerke.unlock.tip", "Gesperrt.").withStyle(ChatFormatting.RED));
        } else {
            String who = Texts.pick(names.get(r.from()), lang);
            out.add(Component.translatableWithFallback("kronwerke.unlock.tip.from", "Gesperrt. Das lernst du bei: %s",
                    Component.literal(who.isEmpty() ? r.from() : who).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.RED));
        }
        for (String line : wrap(Texts.pick(r.text(), lang), 44)) out.add(Component.literal(line).withStyle(ChatFormatting.GRAY));
        out.add(Component.translatableWithFallback("kronwerke.locked.carry", "Einstecken geht, benutzen noch nicht.").withStyle(ChatFormatting.DARK_GRAY));
        return out;
    }

    /** A sentence broken into lines of about that many letters, at its spaces. */
    private static List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (word.isEmpty()) continue;
            if (line.length() > 0 && line.length() + 1 + word.length() > width) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }
}
